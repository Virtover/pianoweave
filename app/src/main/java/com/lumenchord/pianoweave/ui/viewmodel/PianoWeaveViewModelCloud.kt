package com.lumenchord.pianoweave.ui.viewmodel

import com.lumenchord.pianoweave.str
import com.lumenchord.pianoweave.R
import android.content.Context
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.lumenchord.pianoweave.api.GoogleDriveApiFactory
import com.lumenchord.pianoweave.api.isPlaceholder
import com.lumenchord.pianoweave.auth.GoogleAuthManager
import com.lumenchord.pianoweave.cloud.CloudAccountCache
import com.lumenchord.pianoweave.cloud.CloudMidi
import com.lumenchord.pianoweave.cloud.GoogleDriveManager
import com.lumenchord.pianoweave.cloud.LibrarySyncRules
import com.lumenchord.pianoweave.cloud.PendingDetailEdits
import com.lumenchord.pianoweave.cloud.SongSidecarSync
import com.lumenchord.pianoweave.cloud.isCloudFallback
import com.lumenchord.pianoweave.midi.hasEditableDetails
import com.lumenchord.pianoweave.midi.isSharedSourceKey
import com.lumenchord.pianoweave.midi.MidiStorage
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.midi.settleAddedAt
import com.lumenchord.pianoweave.util.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentLinkedQueue
import retrofit2.HttpException

/** Each song is a separate small request, so the time is round trips; matches the Drive client's limit. */
private const val SYNC_CONCURRENCY = GoogleDriveApiFactory.DRIVE_MAX_REQUESTS
private const val TAG = "CloudSync"

private suspend fun <T, R> List<T>.parallelMap(
    semaphore: Semaphore = Semaphore(SYNC_CONCURRENCY),
    block: suspend (T) -> R
): List<R> {
    return coroutineScope {
        map { item -> async { semaphore.withPermit { block(item) } } }.awaitAll()
    }
}

internal fun PianoWeaveViewModel.enableCloudSyncImpl(context: Context) {
    viewModelScope.launch(Dispatchers.Main) {
        showTurnOnCloudSyncConfirmDialog = false
        isCloudSyncEnabled = true
        hasCloudSyncError = false
        cloudSyncError = null
        saveCloudSyncState(context, enabled = true, hasError = false, errorMsg = null)
    }
    refreshCloudSyncImpl(context, showModalProgress = true, uploadPreviousAccountSongs = true)
}

/**
 * A song's Drive backup runs once, when it is saved, and a failure (offline, an expired sign-in) is left to
 * the next sync. Full syncs only run when the user asks or signs in, so such a song could stay on this
 * device alone. Called whenever the app comes to the front: if anything is still waiting for Drive (a song
 * without a cloud copy, a deletion, edited details), a quiet sync catches up. Tried at most once per
 * [CLOUD_CATCH_UP_INTERVAL_MS], so a device that stays offline doesn't retry on every return to the app.
 * Signed-in only: getting a token must never bring up a sign-in prompt here.
 */
internal fun PianoWeaveViewModel.catchUpCloudBackupImpl(context: Context) {
    if (!isCloudSyncEnabled || !isGoogleSignedIn || isRefreshingCloud || isCloudSyncing) return
    val now = android.os.SystemClock.elapsedRealtime()
    if (lastCloudCatchUpAt != 0L && now - lastCloudCatchUpAt < CLOUD_CATCH_UP_INTERVAL_MS) return
    viewModelScope.launch {
        val isBehind = withContext(Dispatchers.IO) {
            MidiStorage.listAll(context).any { song ->
                song.deletionsToPush.isNotEmpty() || song.cloudFileId.isBlank() || PendingDetailEdits.contains(context, song)
            } || SongSidecarSync.isChanged(context)
        }
        // Nothing to send: what the other devices changed is still worth a look now and then (an open song shows it)
        if (!isBehind && lastCloudPullAt != 0L && now - lastCloudPullAt < CLOUD_PULL_INTERVAL_MS) return@launch
        lastCloudCatchUpAt = now
        refreshCloudSyncImpl(context, showModalProgress = false)
    }
}

private const val CLOUD_CATCH_UP_INTERVAL_MS = 2 * 60 * 1000L
/** On a return to the app with nothing to send, a listing of Drive at most this often. */
private const val CLOUD_PULL_INTERVAL_MS = 5 * 60 * 1000L

internal fun PianoWeaveViewModel.refreshCloudSyncImpl(
    context: Context,
    showModalProgress: Boolean = false,
    uploadPreviousAccountSongs: Boolean = false
) {
    if (isRefreshingCloud || isCloudSyncing) return
    lastCloudPullAt = android.os.SystemClock.elapsedRealtime()
    viewModelScope.launch(Dispatchers.IO) {
        withContext(Dispatchers.Main) {
            if (showModalProgress) {
                isCloudSyncing = true
                cloudSyncProgressText = str(R.string.sync_preparing)
            } else {
                isRefreshingCloud = true
            }
            hasCloudSyncError = false
            cloudSyncError = null
        }

        val token = ensureGoogleAuthTokenImpl(context)
        if (token.isNullOrBlank() || googleUserEmail.isBlank()) {
            withContext(Dispatchers.Main) {
                isCloudSyncing = false
                isRefreshingCloud = false
                hasCloudSyncError = true
                cloudSyncError = str(R.string.sync_sign_in_required)
                hasSyncedLibraryThisRun = true
                showCloudSyncErrorDialog = true
                saveCloudSyncState(context, enabled = isCloudSyncEnabled, hasError = true, errorMsg = cloudSyncError)
            }
            return@launch
        }

        // Whose Drive this sync reads, also if the user signs out meanwhile
        val account = googleUserEmail
        val failures = ConcurrentLinkedQueue<String>()

        try {
            GoogleDriveManager.libraryMutex.withLock {
                if (showModalProgress) {
                    withContext(Dispatchers.Main) {
                        cloudSyncProgressText = str(R.string.sync_checking_storage)
                    }
                }

                val initialCloudResult = GoogleDriveManager.listCloudMidis(context, token)
                if (initialCloudResult.isFailure) {
                    val err = initialCloudResult.exceptionOrNull()
                    Log.w(TAG, "Listing cloud library failed", err)
                    withContext(Dispatchers.Main) {
                        hasCloudSyncError = true
                        cloudSyncError = describeSyncError(err)
                        isCloudSyncing = false
                        isRefreshingCloud = false
                        if (showModalProgress) {
                            showCloudSyncErrorDialog = true
                        }
                        saveCloudSyncState(context, enabled = isCloudSyncEnabled, hasError = true, errorMsg = cloudSyncError)
                        hasSyncedLibraryThisRun = true
                        loadSongsImpl(context)
                    }
                    return@launch
                }

                val initialCloudSongs = initialCloudResult.getOrDefault(emptyList()).toMutableList()

                // Only now that the new account's Drive is readable: a failed sign-in must not empty the library.
                adoptCloudAccount(context, account, replaceLibrary = !uploadPreviousAccountSongs, cloudIds = initialCloudSongs.map { it.id }.toSet())

                // Corrupted cloud files: delete in parallel
                val corruptedCloudSongs = initialCloudSongs.filter { it.sizeBytes == 0L || it.name.isBlank() }
                corruptedCloudSongs.parallelMap { GoogleDriveManager.deleteCloudMidi(context, it.id, token) }
                initialCloudSongs.removeAll(corruptedCloudSongs.toSet())
                // A good local song linked to a corrupted copy uploads again; still linked, it would look
                // deleted on another device below and be deleted here too
                val corruptedIds = corruptedCloudSongs.map { it.id }.toSet()
                MidiStorage.listAll(context).filter { it.cloudFileId in corruptedIds }
                    .forEach { MidiStorage.updateCloudFileId(context, it, "") }

                unlinkImportsSharingCloudCopy(context)

                // 1. Deletions before anything else, so nothing below can upload, keep or download a deleted song.
                val allLocalSongs = MidiStorage.listAll(context)
                val deletions = LibrarySyncRules.deletions(
                    local = allLocalSongs,
                    cloud = initialCloudSongs,
                    applyRemoteDeletions = LibrarySyncRules.appliesRemoteDeletions(uploadPreviousAccountSongs, allLocalSongs, initialCloudSongs)
                )
                // Deleted on another device (local files only, no network)
                // One with its own deletions still to push becomes a tombstone, so a failed push isn't forgotten
                deletions.deletedRemotely.forEach {
                    forgetChartEdits(context, it)
                    if (it.deletionsToPush.isEmpty()) MidiStorage.hardDelete(context, it) else MidiStorage.delete(context, it)
                }
                // Deleted here: their cloud copies go (parallel)
                val stillInCloud = deletions.cloudCopies.parallelMap { cloud ->
                    val result = GoogleDriveManager.deleteCloudMidi(context, cloud.id, token)
                    result.exceptionOrNull()?.let { err ->
                        Log.w(TAG, "Cloud deletion failed", err)
                        failures.add(str(R.string.sync_failure_delete, cloud.metadata.title, syncReason(err)))
                    }
                    cloud.takeIf { result.isFailure }
                }.filterNotNull().map { it.id }.toSet()
                Log.i(TAG, "Deletions: ${deletions.tombstones.size} here (${deletions.cloudCopies.size} cloud copies, ${stillInCloud.size} failed), ${deletions.deletedRemotely.size} from other devices")
                // Not downloaded again now either way; a failed deletion is retried on the next sync
                initialCloudSongs.removeAll(deletions.cloudCopies.toSet())
                // A deleted song is forgotten only once its cloud copies are gone. Forgotten earlier, a copy
                // whose deletion failed would come back as a new song on the next sync.
                deletions.tombstones
                    .filter { (_, copies) -> copies.none { it.id in stillInCloud } }
                    .forEach { (song, _) -> MidiStorage.forgetDeleted(song) }

                removeDuplicateCloudCopies(context, initialCloudSongs, MidiStorage.list(context), token)

                // Best effort, so every build reads them directly; the details were already read above
                initialCloudSongs.filter { it.hasLegacyDescription && !it.hasLostMetadata }
                    .parallelMap { GoogleDriveManager.rewriteLegacyDescription(context, it, token) }

                // 2. Both directions, worked out up front from the same snapshot
                val activeLocalSongs = MidiStorage.list(context)
                val remainingCloudByUrl = initialCloudSongs.filterNot { it.videoUrl.isSharedSourceKey }.associateBy { it.videoUrl }
                val remainingCloudById = initialCloudSongs.associateBy { it.id }
                val plan = LibrarySyncRules.transfers(activeLocalSongs, initialCloudSongs)
                val songsToUpload = plan.upload
                val songsToDownload = plan.download
                // Not under the piano roll: a song being practiced keeps its file until a later sync
                val songsToReplace = plan.replace.filter { (song, _) -> song.file != activePracticeSong?.file }

                // Linking is local-only metadata, no network
                plan.link.forEach { (song, cloud) -> MidiStorage.updateCloudFileId(context, song, cloud.id) }

                repairLostMetadata(context, activeLocalSongs, remainingCloudById, remainingCloudByUrl, token)
                syncEditedDetails(context, remainingCloudById, token)
                syncAddedDates(context, remainingCloudById, token)

                val total = songsToUpload.size + songsToDownload.size + songsToReplace.size
                val done = AtomicInteger(0)
                suspend fun reportProgress(label: String) {
                    if (showModalProgress && total > 0) {
                        val n = done.incrementAndGet()
                        withContext(Dispatchers.Main) { cloudSyncProgressText = str(R.string.sync_progress_of, label, n, total) }
                    }
                }

                // 3 + 4. Upload and download concurrently
                val uploaded = ConcurrentLinkedQueue<CloudMidi>()
                // One limit for both directions, so together they never queue up inside the HTTP client
                val transfers = Semaphore(SYNC_CONCURRENCY)
                coroutineScope {
                    val uploads = async {
                        songsToUpload.parallelMap(transfers) { localMidi ->
                            GoogleDriveManager.uploadMidi(context, localMidi, token).fold(
                                onSuccess = {
                                    uploaded.add(it)
                                    MidiStorage.updateCloudFileId(context, localMidi, it.id)
                                    // The new cloud copy already carries any edited details.
                                    PendingDetailEdits.remove(context, localMidi)
                                },
                                onFailure = { err ->
                                    Log.w(TAG, "Upload failed", err)
                                    failures.add(str(R.string.sync_failure_upload, localMidi.metadata.title, syncReason(err)))
                                }
                            )
                            reportProgress(str(R.string.sync_progress_song, localMidi.metadata.title))
                        }
                    }
                    val downloads = async {
                        songsToDownload.parallelMap(transfers) { cloudSong ->
                            GoogleDriveManager.downloadMidiFile(context, cloudSong, token).fold(
                                onSuccess = { stored ->
                                    if (stored.file.exists() && stored.file.length() > 0) {
                                        MidiStorage.updateCloudFileId(context, stored, cloudSong.id)
                                    } else {
                                        failures.add(str(R.string.sync_failure_empty, cloudSong.metadata.title))
                                    }
                                },
                                onFailure = { err ->
                                    Log.w(TAG, "Download failed", err)
                                    failures.add(str(R.string.sync_failure_download, cloudSong.metadata.title, syncReason(err)))
                                }
                            )
                            reportProgress(str(R.string.sync_progress_song, cloudSong.metadata.title))
                        }
                    }
                    val replacements = async {
                        songsToReplace.parallelMap(transfers) { (song, cloudSong) ->
                            // Edited here and not pushed yet: the edit stays, and the next sync pushes it
                            val keepDetails = cloudSong.hasLostMetadata || PendingDetailEdits.contains(context, song)
                            GoogleDriveManager.replaceWithCloudCopy(context, song, cloudSong, keepDetails, token).onFailure { err ->
                                Log.w(TAG, "Replacing with the newer cloud copy failed", err)
                                failures.add(str(R.string.sync_failure_download, cloudSong.metadata.title, syncReason(err)))
                            }
                            reportProgress(str(R.string.sync_progress_song, cloudSong.metadata.title))
                        }
                    }
                    uploads.await()
                    downloads.await()
                    replacements.await()
                }

                // 5. Song sidecars (sheet music) of the songs both sides have: requests only for songs where one side changed
                val sidecarDigests = syncSongSidecars(context, initialCloudSongs + uploaded, token)

                // What Drive holds now, so a transcription can take a song from it instead of the server
                val cloudLibrary = (initialCloudSongs + uploaded).map { cloud ->
                    sidecarDigests[cloud.id]?.let { cloud.copy(sidecarDigest = it.ifEmpty { null }) } ?: cloud
                }
                CloudAccountCache.saveCloudSongs(context, cloudLibrary)
                withContext(Dispatchers.Main) { cloudSongs = cloudLibrary }
            }

            // Best effort, and never a sync error: the songs are what the sync is about
            syncAccountProgressImpl(context, token)

            withContext(Dispatchers.Main) {
                hasCloudSyncError = failures.isNotEmpty()
                cloudSyncError = if (failures.isNotEmpty()) {
                    buildString {
                        append(str(R.string.sync_completed_with_errors))
                        append(failures.joinToString("\n") { "• $it" })
                    }
                } else {
                    null
                }
                isCloudSyncing = false
                isRefreshingCloud = false
                if (hasCloudSyncError && showModalProgress) {
                    showCloudSyncErrorDialog = true
                }
                // Enabled as the user left it: signing out during a sync turned it off, and it stays off
                saveCloudSyncState(context, enabled = isCloudSyncEnabled, hasError = hasCloudSyncError, errorMsg = cloudSyncError)
                hasSyncedLibraryThisRun = true
                loadSongsImpl(context)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cloud sync failed", e)
            withContext(Dispatchers.Main) {
                hasCloudSyncError = true
                cloudSyncError = describeSyncError(e)
                isCloudSyncing = false
                isRefreshingCloud = false
                if (showModalProgress) {
                    showCloudSyncErrorDialog = true
                }
                saveCloudSyncState(context, enabled = isCloudSyncEnabled, hasError = true, errorMsg = cloudSyncError)
                hasSyncedLibraryThisRun = true
                loadSongsImpl(context)
            }
        }
    }
}

/**
 * Brings every linked song's sidecars and its Drive copy together ([SongSidecarSync.sync]). Never a sync error: a song's
 * sidecars that fail come at the next sync, and the sheet music from the server meanwhile. Returns the digests that
 * changed, by Drive file id ("" for none).
 */
private suspend fun syncSongSidecars(context: Context, cloud: List<CloudMidi>, token: String): Map<String, String> {
    SongSidecarSync.clearChanged(context)
    val cloudById = cloud.associateBy { it.id }
    SongSidecarSync.states(context).retainOnly(cloudById.keys)
    val linked = MidiStorage.list(context).mapNotNull { song -> cloudById[song.cloudFileId]?.let { song to it } }
    val changed = java.util.concurrent.ConcurrentHashMap<String, String>()
    val failed = AtomicInteger(0)
    linked.parallelMap { (song, copy) ->
        SongSidecarSync.sync(context, song, copy, token).fold(
            onSuccess = { digest -> if (digest != copy.sidecarDigest) changed[copy.id] = digest.orEmpty() },
            onFailure = { failed.incrementAndGet() }
        )
    }
    // Kept for the next return to the app
    if (failed.get() > 0) SongSidecarSync.markChanged(context)
    Log.i(TAG, "Sidecars: ${linked.size} songs, ${changed.size} changed in Drive, ${failed.get()} failed")
    return changed
}

/**
 * Before the server is asked for [song]'s sheet music: takes what its Drive copy brings that this device hasn't taken
 * yet (made on another device). One download, only when the last listing says there is something; waits for a running
 * sync, at most 20 s. True if Drive was read (the store is worth reading again).
 */
internal suspend fun PianoWeaveViewModel.takeSidecarsFromDriveImpl(context: Context, song: StoredMidi): Boolean {
    if (!isCloudSyncEnabled || !isGoogleSignedIn || song.cloudFileId.isBlank()) return false
    val cloud = cloudSongs.ifEmpty { withContext(Dispatchers.IO) { CloudAccountCache.loadCloudSongs(context) } }
        .firstOrNull { it.id == song.cloudFileId } ?: return false
    if (!SongSidecarSync.hasUntaken(context, cloud)) return false
    val token = googleToken.takeIf { it.isNotBlank() } ?: return false
    val result = withTimeoutOrNull(20_000L) {
        GoogleDriveManager.libraryMutex.withLock { SongSidecarSync.sync(context, song, cloud, token, mayUpload = false) }
    }
    return result?.isSuccess == true
}

internal fun PianoWeaveViewModel.disableCloudSyncImpl(context: Context) {
    isCloudSyncEnabled = false
    hasCloudSyncError = false
    cloudSyncError = null
    showTurnOffCloudSyncConfirmDialog = false
    saveCloudSyncState(context, enabled = false, hasError = false, errorMsg = null)
}

/** A cloud copy whose metadata was lost (placeholder) or never readable (no description: "cloud://" URL). */
private val CloudMidi.hasLostMetadata: Boolean
    get() = metadata.isPlaceholder || metadata.isCloudFallback || videoUrl.startsWith("cloud://")

/**
 * A local song without real details: a placeholder, or the stand-in from the Drive file name given
 * when the cloud copy's description couldn't be read (release builds once stored it unreadably).
 */
private val StoredMidi.hasLostMetadata: Boolean
    get() = metadata.isPlaceholder || metadata.isCloudFallback

/**
 * Older versions linked imports with the same file name to one cloud copy by their shared key. Keeps one
 * link per cloud copy and unlinks the rest, so they upload as copies of their own; otherwise deleting one
 * would delete the others' cloud copy too.
 */
private fun unlinkImportsSharingCloudCopy(context: Context) {
    MidiStorage.list(context)
        .filter { it.videoUrl.isSharedSourceKey && it.cloudFileId.isNotBlank() }
        .groupBy { it.cloudFileId }
        .values
        .flatMap { it.drop(1) }
        .forEach { MidiStorage.updateCloudFileId(context, it, "") }
}

/**
 * Older versions uploaded every finished transcription twice, and sometimes a copy with its metadata
 * lost; a song transcribed again after its deletion failed is there twice too. Keeps one copy per
 * transcription URL ([LibrarySyncRules.copyToKeep]) and deletes the rest. Updates [cloudSongs] in place.
 * Local links to a deleted copy are left to [LibrarySyncRules.transfers], which also decides whether the
 * kept one's notes must come with the link.
 */
private suspend fun removeDuplicateCloudCopies(
    context: Context,
    cloudSongs: MutableList<CloudMidi>,
    localSongs: List<StoredMidi>,
    token: String
) {
    // Only transcriptions: imported files are keyed by file name, so two different imports can share a URL.
    val duplicateGroups = cloudSongs
        .filter { it.videoUrl.startsWith("http://") || it.videoUrl.startsWith("https://") }
        .groupBy { it.videoUrl }
        .values
        .filter { it.size > 1 }
    if (duplicateGroups.isEmpty()) return

    val linkedIds = localSongs.map { it.cloudFileId }.filter { it.isNotBlank() }.toSet()
    for (copies in duplicateGroups) {
        val extras = copies - LibrarySyncRules.copyToKeep(copies, linkedIds) { it.hasLostMetadata }
        val deleted = extras.parallelMap { copy ->
            copy.takeIf { GoogleDriveManager.deleteCloudMidi(context, copy.id, token).isSuccess }
        }.filterNotNull()
        cloudSongs.removeAll(deleted.toSet())
    }
}

/**
 * Restores metadata that older versions lost: if only one side of a local/cloud pair still has real
 * metadata, it is copied to the other side.
 */
private suspend fun repairLostMetadata(
    context: Context,
    localSongs: List<StoredMidi>,
    cloudById: Map<String, CloudMidi>,
    cloudByUrl: Map<String, CloudMidi>,
    token: String
) {
    val cloudCopiesToFix = mutableListOf<Pair<CloudMidi, StoredMidi>>()
    for (local in localSongs) {
        val cloud = cloudById[local.cloudFileId] ?: cloudByUrl[local.videoUrl] ?: continue
        when {
            local.hasLostMetadata && !cloud.hasLostMetadata ->
                MidiStorage.updateMetadata(context, local, cloud.metadata)
            !local.hasLostMetadata && cloud.hasLostMetadata ->
                cloudCopiesToFix += cloud to local
        }
    }
    // Best effort: a failed repair is retried on the next sync.
    cloudCopiesToFix.parallelMap { (cloud, local) -> GoogleDriveManager.updateCloudMetadata(context, cloud.id, local, token) }
}

/**
 * Carries title/artist edits of songs without a source link both ways: details edited here (still
 * pending) are written to the cloud copy, otherwise the cloud copy's details (perhaps edited on
 * another device) replace the local ones. Re-reads the library, as linking above changes cloud ids.
 */
private suspend fun syncEditedDetails(
    context: Context,
    cloudById: Map<String, CloudMidi>,
    token: String
) {
    val localSongs = MidiStorage.list(context)
    PendingDetailEdits.retainOnly(context, localSongs)
    val toPush = mutableListOf<StoredMidi>()
    for (local in localSongs.filter { it.hasEditableDetails }) {
        val cloud = cloudById[local.cloudFileId] ?: continue
        when {
            PendingDetailEdits.contains(context, local) -> toPush += local
            !cloud.hasLostMetadata && !sameDetails(local, cloud) -> MidiStorage.updateMetadata(
                context, local, local.metadata.copy(title = cloud.metadata.title, author = cloud.metadata.author)
            )
        }
    }
    // Best effort: a song that fails stays pending and is retried on the next sync.
    toPush.parallelMap { song ->
        if (GoogleDriveManager.updateCloudMetadata(context, song.cloudFileId, song, token).isSuccess) {
            PendingDetailEdits.remove(context, song)
        }
    }
}

/**
 * Gives each song and its cloud copy the same "added" date, so the library is in the same order on
 * every device. Runs after [syncEditedDetails], so a copy rewritten here already has the same details.
 */
private suspend fun syncAddedDates(
    context: Context,
    cloudById: Map<String, CloudMidi>,
    token: String
) {
    val toPush = mutableListOf<StoredMidi>()
    for (local in MidiStorage.list(context)) {
        val cloud = cloudById[local.cloudFileId] ?: continue
        val settled = settleAddedAt(local.addedAt, cloud.addedAt, cloud.createdTime)
        if (local.addedAt != settled) MidiStorage.updateAddedAt(context, local, settled)
        if (cloud.addedAt != settled) toPush += local.copy(addedAt = settled)
    }
    // Best effort: a failed update is retried on the next sync.
    toPush.parallelMap { song -> GoogleDriveManager.updateCloudMetadata(context, song.cloudFileId, song, token) }
}

/** Compared the way the .meta file stores them, which turns line breaks into spaces. */
private fun sameDetails(local: StoredMidi, cloud: CloudMidi): Boolean {
    fun String.stored() = replace(Regex("[\r\n]+"), " ").trim()
    return local.metadata.title.stored() == cloud.metadata.title.stored() &&
        local.metadata.author.stored() == cloud.metadata.author.stored()
}

/**
 * The local library's cloud links belong to the account it was last synced with. After a switch to
 * another account they are dropped first: with [replaceLibrary] (switch while sync is on) the old
 * account's songs are removed so the new account's library replaces them; otherwise (sync turned on
 * after a switch) they are kept and uploaded to the new account.
 *
 * The links also belong to one Drive app folder, which is per Google Cloud project: another Google
 * client ID (Server Settings) can mean another, empty folder. Every linked song would then look deleted
 * on another device and be deleted here, so if none of the links is in [cloudIds] after the client ID
 * changed, the songs are kept and unlinked instead, and upload to the new folder.
 */
private suspend fun PianoWeaveViewModel.adoptCloudAccount(context: Context, currentAccount: String, replaceLibrary: Boolean, cloudIds: Set<String>) {
    val prefs = AppPrefs.get(context)
    val libraryAccount = prefs.getString(AppPrefs.CLOUD_LIBRARY_ACCOUNT, null)
    val libraryClientId = prefs.getString(AppPrefs.CLOUD_LIBRARY_CLIENT_ID, null)
    val currentClientId = GoogleAuthManager.getActiveClientId(context)
    val linkedIds = MidiStorage.listAll(context).map { it.cloudFileId }.filter { it.isNotBlank() }
    val switchedAccount = !libraryAccount.isNullOrBlank() && !libraryAccount.equals(currentAccount, ignoreCase = true)
    val switchedFolder = !switchedAccount && !libraryClientId.isNullOrBlank() && libraryClientId != currentClientId &&
        linkedIds.isNotEmpty() && linkedIds.none { it in cloudIds }
    if (switchedAccount || switchedFolder) {
        MidiStorage.detachFromCloudAccount(context, removeSyncedSongs = switchedAccount && replaceLibrary)
        CloudAccountCache.clearCache(context)
        withContext(Dispatchers.Main) { cloudSongs = emptyList() }
    }
    prefs.edit()
        .putString(AppPrefs.CLOUD_LIBRARY_ACCOUNT, currentAccount)
        .putString(AppPrefs.CLOUD_LIBRARY_CLIENT_ID, currentClientId)
        .apply()
}

private fun PianoWeaveViewModel.describeSyncError(error: Throwable?): String =
    when ((error as? HttpException)?.code()) {
        401 -> str(R.string.sync_error_expired, googleUserEmail)
        403 -> str(R.string.sync_error_not_granted, googleUserEmail)
        else -> error?.let { connectionMessage(it, DRIVE) }
            ?: str(R.string.sync_error_generic, error?.localizedMessage ?: str(R.string.sync_error_connect))
    }

/** Why a Drive transfer failed, for a line of the sync's error list. */
private fun PianoWeaveViewModel.syncReason(err: Throwable): String =
    connectionMessage(err, DRIVE) ?: err.localizedMessage ?: str(R.string.sync_unknown_error)

/** How connection messages name Drive: "Couldn't reach Google Drive." */
internal const val DRIVE = "Google Drive"
