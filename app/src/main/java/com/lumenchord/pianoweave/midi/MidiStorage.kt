package com.lumenchord.pianoweave.midi

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.lumenchord.pianoweave.api.VideoMetadata
import com.lumenchord.pianoweave.api.placeholderMetadata
import com.lumenchord.pianoweave.util.AppPrefs
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class StoredMidi(
    val file: File,
    val videoUrl: String,
    val metadata: VideoMetadata,
    val isDeleted: Boolean = false,
    val deletedAt: Long = 0L,
    val cloudFileId: String = "",
    /** When the song was first added to the library (on any device). Orders the library and syncs through Drive. */
    val addedAt: Long = 0L,
    /**
     * The difficulty chosen for a song with several results ([MidiVariants]), on this device; blank until
     * one is chosen. Kept with the song, so each song opens as it was left.
     */
    val selectedVariant: String = "",
    /** Earlier deletions of this key still to be pushed to Drive: it was added again before they were. */
    val pendingDeletions: List<PendingDeletion> = emptyList()
) {
    /** Every deletion this record stands for: its own, if it is a tombstone, and the earlier ones. */
    val deletionsToPush: List<PendingDeletion>
        get() = if (isDeleted) pendingDeletions + PendingDeletion(cloudFileId, deletedAt) else pendingDeletions
}

/** A song deleted here at [deletedAt], linked then to the Drive file [cloudFileId] (blank: never linked). */
data class PendingDeletion(val cloudFileId: String, val deletedAt: Long) {
    companion object {
        private val ENTRY = Regex("([A-Za-z0-9_-]*)@([0-9]{1,18})")

        /** Line 18 of the record: "id@time" entries. Anything else there is ignored. */
        fun parse(line: String?): List<PendingDeletion> = line.orEmpty().split(' ').mapNotNull { entry ->
            ENTRY.matchEntire(entry)?.let { PendingDeletion(it.groupValues[1], it.groupValues[2].toLong()) }
        }

        fun format(deletions: List<PendingDeletion>): String =
            deletions.distinct().joinToString(" ") { "${it.cloudFileId}@${it.deletedAt}" }
    }
}

/**
 * Songs from a link get their details from the hosting service; songs without one (uploaded files,
 * recordings, imported MIDI, cloud copies with no source) only have what the user gives them.
 */
val StoredMidi.hasEditableDetails: Boolean
    get() = !videoUrl.startsWith("http://") && !videoUrl.startsWith("https://")

/**
 * Imports made before keys were unique were keyed "file://<file name>", so two imports of the same file
 * share a key. Such songs are matched only by their cloud file id, never by key.
 */
val String.isSharedSourceKey: Boolean
    get() = startsWith("file://")

object MidiStorage {

    private const val DIRECTORY = "midi"
    private const val METADATA_EXTENSION = ".meta"
    private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000L
    private const val TEMP_MARKER = ".tmp-"
    private const val STALE_TEMP_MS = 60L * 60 * 1000L
    private const val PURGE_INTERVAL_NS = 10L * 60 * 1_000_000_000L
    private val LINE_BREAKS = Regex("[\r\n]+")

    /**
     * Guards every write to the library. Together with [writeAtomically] this keeps a reader from ever
     * seeing a half-written .meta file, and a read-modify-write (cloud id, soft delete) from writing a
     * half-read one back, which used to replace real metadata with "Piano Performance" for good.
     */
    private val writeLock = Any()

    /** Writes via a temp file and an atomic rename, so readers see either the old or the new file. */
    private fun writeAtomically(target: File, write: (File) -> Unit) {
        val temp = File(target.parentFile, target.name + TEMP_MARKER + System.nanoTime())
        try {
            write(temp)
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    private fun writeTextAtomically(target: File, text: String) = writeAtomically(target) { it.writeText(text) }

    /** The .meta format is one value per line, so a stray line break must never reach the file. */
    private fun metadataLines(videoUrl: String, metadata: VideoMetadata): List<String> =
        listOf<String?>(
            videoUrl,
            metadata.title,
            metadata.author,
            metadata.channel,
            metadata.channel_id,
            metadata.channel_url,
            metadata.upload_date,
            metadata.duration.toString(),
            metadata.thumbnail,
            metadata.webpage_url,
            metadata.view_count.toString(),
            metadata.like_count.toString()
        ).map { it.orEmpty().replace(LINE_BREAKS, " ") }

    private fun writeRecord(
        metadataFile: File,
        videoUrl: String,
        metadata: VideoMetadata,
        addedAt: Long,
        pendingDeletions: List<PendingDeletion> = emptyList()
    ) {
        var lines = metadataLines(videoUrl, metadata) + listOf("false", "0", "", addedAt.toString())
        if (pendingDeletions.isNotEmpty()) lines = lines + listOf("", PendingDeletion.format(pendingDeletions))
        writeTextAtomically(metadataFile, lines.joinToString("\n"))
    }

    /** Applies [change] to the lines of [metadataFile] (padded to the full 16-line layout) under the write lock. */
    private fun updateRecordLines(metadataFile: File, change: (MutableList<String>) -> Unit) {
        synchronized(writeLock) {
            if (!metadataFile.exists()) return
            val lines = metadataFile.readLines().toMutableList()
            while (lines.size < 12) lines.add("")
            if (lines.size < 13) lines.add("false")
            if (lines.size < 14) lines.add("0")
            if (lines.size < 15) lines.add("")
            if (lines.size < 16) lines.add("")
            change(lines)
            writeTextAtomically(metadataFile, lines.joinToString("\n"))
        }
    }

    private fun metadataFileFor(context: Context, storedMidi: StoredMidi) =
        File(directory(context), storedMidi.file.nameWithoutExtension + METADATA_EXTENSION)

    private fun directory(context: Context): File {
        return File(
            context.filesDir,
            DIRECTORY
        ).also {
            it.mkdirs()
        }
    }

    private fun idForUrl(url: String): String {
        val digest = MessageDigest
            .getInstance("SHA-256")
            .digest(url.trim().toByteArray())

        return digest.joinToString("") {
            "%02x".format(it)
        }
    }

    /**
     * The library's song for [videoUrl], if it has one. A song deleted from the library doesn't count:
     * transcribing its link again must give a song that shows, not reopen the deleted one.
     */
    fun find(
        context: Context,
        videoUrl: String
    ): File? {
        val id = idForUrl(videoUrl)
        val dir = directory(context)
        val midiFile = File(dir, "$id.mid")
        if (!midiFile.exists() || midiFile.length() == 0L) return null
        val (isDeleted, _, _) = readDeletionAndCloudId(File(dir, "$id$METADATA_EXTENSION"))
        return midiFile.takeUnless { isDeleted }
    }

    private fun readDeletionAndCloudId(metadataFile: File): Triple<Boolean, Long, String> {
        if (!metadataFile.exists()) return Triple(false, 0L, "")
        return try {
            deletionAndCloudId(metadataFile.readLines())
        } catch (_: Exception) {
            Triple(false, 0L, "")
        }
    }

    /**
     * What a song saved over the record in [metadataFile] must remember of it: deletions not pushed to Drive
     * yet. Without them the old cloud copy would count as this song's, and the new notes might never upload.
     */
    internal fun unpushedDeletions(metadataFile: File, isSynced: Boolean): List<PendingDeletion> {
        val lines = runCatching { metadataFile.takeIf { it.exists() }?.readLines() }.getOrNull() ?: return emptyList()
        val (isDeleted, deletedAt, cloudFileId) = deletionAndCloudId(lines)
        val own = PendingDeletion(cloudFileId, deletedAt).takeIf { isDeleted }
        return (PendingDeletion.parse(lines.getOrNull(17)) + listOfNotNull(own))
            .filter { isSynced || it.cloudFileId.isNotBlank() }
    }

    private fun setPendingDeletions(metadataFile: File, change: (List<PendingDeletion>) -> List<PendingDeletion>) {
        try {
            updateRecordLines(metadataFile) { lines ->
                val current = PendingDeletion.parse(lines.getOrNull(17))
                val changed = change(current)
                if (changed != current) {
                    while (lines.size < 18) lines.add("")
                    lines[17] = PendingDeletion.format(changed)
                }
            }
        } catch (_: Exception) {} // Kept, and pushed again at the next sync
    }

    private fun isSynced(context: Context): Boolean =
        !AppPrefs.get(context).getString(AppPrefs.CLOUD_LIBRARY_ACCOUNT, null).isNullOrBlank()

    private fun deletionAndCloudId(lines: List<String>): Triple<Boolean, Long, String> {
        val isDeleted = if (lines.size >= 13) lines[12].toBooleanStrictOrNull() ?: false else false
        val deletedAt = if (lines.size >= 14) lines[13].toLongOrNull() ?: 0L else 0L
        val cloudFileId = if (lines.size >= 15) lines[14].trim() else ""
        return Triple(isDeleted, deletedAt, cloudFileId)
    }

    fun updateCloudFileId(context: Context, storedMidi: StoredMidi, cloudFileId: String) {
        try {
            updateRecordLines(metadataFileFor(context, storedMidi)) { lines -> lines[14] = cloudFileId }
        } catch (_: Exception) {}
    }

    /** Line 17 of the record; older versions keep lines they don't know when they rewrite one. */
    fun updateSelectedVariant(context: Context, storedMidi: StoredMidi, variant: String) {
        try {
            updateRecordLines(metadataFileFor(context, storedMidi)) { lines ->
                if (lines.size < 17) lines.add("")
                lines[16] = variant
            }
        } catch (_: Exception) {}
    }

    /** The stored difficulty of [storedMidi] as it is on disk now ([StoredMidi.selectedVariant] may be older). */
    fun readSelectedVariant(context: Context, storedMidi: StoredMidi): String =
        runCatching { metadataFileFor(context, storedMidi).readLines().getOrNull(16)?.trim() }.getOrNull().orEmpty()

    fun updateAddedAt(context: Context, storedMidi: StoredMidi, addedAt: Long) {
        try {
            updateRecordLines(metadataFileFor(context, storedMidi)) { lines -> lines[15] = addedAt.toString() }
        } catch (_: Exception) {}
    }

    /**
     * Records written before the date was stored fall back to the .mid file's time, which is when this
     * device saved it. Cloud sync then settles every copy on the earliest date (see [settleAddedAt]).
     */
    private fun readAddedAt(lines: List<String>, midiFile: File): Long =
        lines.getOrNull(15)?.trim()?.toLongOrNull()?.takeIf { it > 0L } ?: midiFile.lastModified()

    /** Replaces a song's metadata, keeping its source URL, deletion state and cloud file id. */
    fun updateMetadata(context: Context, storedMidi: StoredMidi, metadata: VideoMetadata) {
        try {
            updateRecordLines(metadataFileFor(context, storedMidi)) { lines ->
                metadataLines(lines[0], metadata).forEachIndexed { index, value -> if (index > 0) lines[index] = value }
            }
        } catch (_: Exception) {}
    }

    /**
     * Detaches the library from the Google account it was synced with. Soft-deleted songs are purged
     * (their pending cloud deletion belongs to that account). Songs synced to it are either removed
     * ([removeSyncedSongs], the library is being replaced by the new account's) or unlinked so they
     * upload to the new account. Songs that never reached the cloud are always kept.
     */
    fun detachFromCloudAccount(context: Context, removeSyncedSongs: Boolean) {
        synchronized(writeLock) {
            for (song in listAll(context)) {
                setPendingDeletions(metadataFileFor(context, song)) { emptyList() }
                when {
                    song.isDeleted -> hardDelete(context, song)
                    song.cloudFileId.isBlank() -> Unit
                    removeSyncedSongs -> hardDelete(context, song)
                    else -> updateCloudFileId(context, song, "")
                }
            }
        }
    }

    /** When each library folder was last purged ([System.nanoTime], which never jumps with the clock). */
    private val lastPurgeAt = ConcurrentHashMap<String, Long>()

    /**
     * Runs [purgeExpiredDeletedSongs] at most once per [PURGE_INTERVAL_NS]. It used to run on every listing
     * (a cloud sync lists the library about 8 times), reading every record again each time. Neither of its
     * limits (30 days, 1 hour) needs better precision.
     */
    private fun purgeIfDue(dir: File, nowNanos: Long, nowMillis: Long, keepTombstones: Boolean) {
        val last = lastPurgeAt[dir.path]
        if (last != null && nowNanos - last < PURGE_INTERVAL_NS) return
        lastPurgeAt[dir.path] = nowNanos
        purgeExpiredDeletedSongs(dir, nowMillis, keepTombstones)
    }

    private fun purgeExpiredDeletedSongs(dir: File, nowMillis: Long, keepTombstones: Boolean) {
        // Temp files left behind by a crash mid-write
        dir.listFiles()
            ?.filter { TEMP_MARKER in it.name && nowMillis - it.lastModified() > STALE_TEMP_MS }
            ?.forEach { it.delete() }
        // A deleted song of a library synced with Drive is its deletion still to be pushed there (a sync
        // forgets it once its cloud copy is gone); expired, the song would come back with the next sync.
        if (keepTombstones) return
        dir.listFiles()
            ?.filter { it.extension == "meta" }
            ?.forEach { metaFile ->
                // Checked again under the lock: a song saved again at the same key since (a link transcribed
                // again, a download) rewrites the record as not deleted, and must not be removed.
                synchronized(writeLock) {
                    val (isDeleted, deletedAt, _) = readDeletionAndCloudId(metaFile)
                    if (isDeleted && deletedAt > 0L && (nowMillis - deletedAt > THIRTY_DAYS_MS)) {
                        val midiFile = File(dir, metaFile.nameWithoutExtension + ".mid")
                        midiFile.delete()
                        metaFile.delete()
                    }
                }
            }
    }

    fun saveBytes(
        context: Context,
        videoUrl: String,
        metadata: VideoMetadata?,
        bytes: ByteArray,
        addedAt: Long? = null,
        storageKey: String = videoUrl
    ): StoredMidi = store(context, videoUrl, metadata, addedAt, storageKey) { target -> target.writeBytes(bytes) }

    /**
     * Replaces [song]'s file with [bytes] of the cloud copy [cloudFileId], keeping its other record lines
     * (the chosen difficulty). Null [metadata] keeps the details. False, with nothing changed, if the song was
     * deleted, transcribed again or linked elsewhere since [song] was read.
     */
    fun replaceContent(song: StoredMidi, bytes: ByteArray, cloudFileId: String, metadata: VideoMetadata?, addedAt: Long): Boolean {
        val metadataFile = File(song.file.parentFile, song.file.nameWithoutExtension + METADATA_EXTENSION)
        synchronized(writeLock) {
            if (!metadataFile.exists()) return false
            val (isDeleted, _, linkedId) = readDeletionAndCloudId(metadataFile)
            if (isDeleted || linkedId != song.cloudFileId) return false
            writeAtomically(song.file) { it.writeBytes(bytes) }
            updateRecordLines(metadataFile) { lines ->
                if (metadata != null) {
                    metadataLines(lines[0], metadata).forEachIndexed { index, value -> if (index > 0) lines[index] = value }
                }
                lines[14] = cloudFileId
                lines[15] = addedAt.toString()
            }
            return true
        }
    }

    /**
     * [addedAt] is given for songs that already exist elsewhere (cloud copies); new songs get the current time.
     * [storageKey] names the local files; it differs from [videoUrl] only when that is shared by several songs.
     */
    private fun store(
        context: Context,
        videoUrl: String,
        metadata: VideoMetadata?,
        addedAt: Long? = null,
        storageKey: String = videoUrl,
        writeMidi: (File) -> Unit
    ): StoredMidi {
        val id = idForUrl(storageKey)
        val dir = directory(context)
        val midiFile = File(dir, "$id.mid")
        val metadataFile = File(dir, "$id$METADATA_EXTENSION")
        val stableUrl = videoUrl.trim()
        val stableMetadata = metadata ?: placeholderMetadata(stableUrl)
        val isSynced = isSynced(context)
        val stableAddedAt = addedAt?.takeIf { it > 0L } ?: System.currentTimeMillis()

        // The (possibly slow) download goes to a temp file first; only the swap into place is locked.
        val tempMidi = File(dir, midiFile.name + TEMP_MARKER + System.nanoTime())
        try {
            writeMidi(tempMidi)
            synchronized(writeLock) {
                Files.move(tempMidi.toPath(), midiFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                writeRecord(metadataFile, stableUrl, stableMetadata, stableAddedAt, unpushedDeletions(metadataFile, isSynced))
            }
        } finally {
            tempMidi.delete()
        }

        return StoredMidi(
            file = midiFile,
            videoUrl = stableUrl,
            metadata = stableMetadata,
            isDeleted = false,
            deletedAt = 0L,
            cloudFileId = "",
            addedAt = stableAddedAt
        )
    }

    fun listAll(context: Context): List<StoredMidi> =
        listIn(directory(context), keepTombstones = isSynced(context))

    /**
     * [listAll] for the library folder [dir]; the clocks are parameters for tests. [keepTombstones]: the
     * library is synced with a Google account, so deleted songs never expire (see [purgeExpiredDeletedSongs]).
     */
    internal fun listIn(
        dir: File,
        nowNanos: Long = System.nanoTime(),
        nowMillis: Long = System.currentTimeMillis(),
        keepTombstones: Boolean = false
    ): List<StoredMidi> {
        purgeIfDue(dir, nowNanos, nowMillis, keepTombstones)

        return dir
            .listFiles()
            ?.filter {
                it.extension == "mid" &&
                        it.exists() &&
                        it.length() > 0
            }
            ?.mapNotNull { midiFile ->
                val metadataFile = File(
                    dir,
                    midiFile.nameWithoutExtension + METADATA_EXTENSION
                )

                if (!metadataFile.exists()) return@mapNotNull null

                // Reads don't take the write lock, so the song may be deleted between the check and here.
                // Read once: every field comes from the same version of the record (writes are atomic renames).
                val lines = runCatching { metadataFile.readLines() }.getOrNull()
                if (lines.isNullOrEmpty()) return@mapNotNull null

                val (isDeleted, deletedAt, cloudFileId) = deletionAndCloudId(lines)
                val originalUrl = lines[0]
                val metadata = metadataFrom(lines)

                StoredMidi(
                    file = midiFile,
                    videoUrl = originalUrl,
                    metadata = metadata,
                    isDeleted = isDeleted,
                    deletedAt = deletedAt,
                    cloudFileId = cloudFileId,
                    addedAt = readAddedAt(lines, midiFile),
                    selectedVariant = lines.getOrNull(16)?.trim().orEmpty(),
                    pendingDeletions = PendingDeletion.parse(lines.getOrNull(17))
                )
            }
            // Newest first. The URL breaks ties the same way everywhere (file names of imports differ per device).
            ?.sortedWith(compareByDescending<StoredMidi> { it.addedAt }.thenBy { it.videoUrl })
            ?: emptyList()
    }

    fun list(context: Context): List<StoredMidi> {
        return listAll(context).filterNot { it.isDeleted }
    }

    private fun metadataFrom(lines: List<String>): VideoMetadata {
        if (lines.size < 12) {
            return fallbackMetadata(
                videoUrl = lines.firstOrNull()?.trim().orEmpty().ifBlank { "Unknown source" }
            )
        }

        return try {
            VideoMetadata(
                title = lines[1],
                author = lines[2],
                channel = lines[3],
                channel_id = lines[4],
                channel_url = lines[5],
                upload_date = lines[6],
                duration = lines[7].toFloat(),
                thumbnail = lines[8],
                webpage_url = lines[9],
                view_count = lines[10].toLong(),
                like_count = lines[11].toLong()
            )
        } catch (e: Exception) {
            fallbackMetadata(
                videoUrl = lines.firstOrNull()?.trim().orEmpty().ifBlank { "Unknown source" }
            )
        }
    }

    private fun fallbackMetadata(videoUrl: String = "Unknown source"): VideoMetadata = placeholderMetadata(videoUrl)

    fun delete(
        context: Context,
        storedMidi: StoredMidi
    ) {
        val metadataFile = metadataFileFor(context, storedMidi)
        if (!metadataFile.exists()) {
            storedMidi.file.delete()
            return
        }

        try {
            val deletedTime = System.currentTimeMillis()
            updateRecordLines(metadataFile) { lines ->
                lines[12] = "true"
                lines[13] = deletedTime.toString()
            }
        } catch (_: Exception) {
            hardDelete(context, storedMidi)
        }
    }

    fun hardDelete(
        context: Context,
        storedMidi: StoredMidi
    ) {
        synchronized(writeLock) {
            storedMidi.file.delete()
            metadataFileFor(context, storedMidi).delete()
        }
    }

    /**
     * The deletions [storedMidi] stood for when it was read have reached Drive: a tombstone is removed for
     * good, unless it changed since (transcribing its link again, or downloading it, reuses the same files,
     * and that new song must stay), and a song added again just forgets them.
     */
    fun forgetDeleted(storedMidi: StoredMidi) {
        val metadataFile = File(storedMidi.file.parentFile, storedMidi.file.nameWithoutExtension + METADATA_EXTENSION)
        synchronized(writeLock) {
            if (!metadataFile.exists()) {
                if (storedMidi.isDeleted) storedMidi.file.delete()
                return
            }
            val (isDeleted, deletedAt, _) = readDeletionAndCloudId(metadataFile)
            if (storedMidi.isDeleted && isDeleted && deletedAt == storedMidi.deletedAt) {
                storedMidi.file.delete()
                metadataFile.delete()
            } else {
                setPendingDeletions(metadataFile) { it - storedMidi.deletionsToPush.toSet() }
            }
        }
    }

    fun importFile(
        context: Context,
        uri: Uri
    ): StoredMidi {
        val fileName = getOriginalFileName(context, uri)

        // Read and verify the "MThd" magic header bytes (0x4D, 0x54, 0x68, 0x64)
        val headerBytes = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(4)
                val bytesRead = input.read(buffer)
                if (bytesRead < 4) ByteArray(0) else buffer
            } ?: ByteArray(0)
        } catch (e: Exception) {
            ByteArray(0)
        }

        val isValidMidiHeader = headerBytes.size == 4 &&
                headerBytes[0] == 'M'.code.toByte() &&
                headerBytes[1] == 'T'.code.toByte() &&
                headerBytes[2] == 'h'.code.toByte() &&
                headerBytes[3] == 'd'.code.toByte()

        if (!isValidMidiHeader) {
            throw IllegalArgumentException("Selected file '$fileName' is not a valid MIDI track (.mid / .midi).")
        }

        val title = fileName.substringBeforeLast('.')
        val id = idForUrl(uri.toString() + "_" + System.currentTimeMillis())
        val dir = directory(context)
        val midiFile = File(dir, "$id.mid")
        val metadataFile = File(dir, "$id$METADATA_EXTENSION")

        synchronized(writeLock) {
            writeAtomically(midiFile) { target ->
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }

        // Unique per import, so importing the same file twice gives two songs that sync independently.
        val stableUrl = "import://$id/$fileName"
        val metadata = VideoMetadata(
            title = title.ifBlank { "Imported MIDI" },
            author = "Device Storage",
            channel = "Local Import",
            channel_id = "",
            channel_url = "",
            upload_date = "",
            duration = 0f,
            thumbnail = "",
            webpage_url = stableUrl,
            view_count = 0L,
            like_count = 0L
        )

        val addedAt = System.currentTimeMillis()
        synchronized(writeLock) {
            writeRecord(metadataFile, stableUrl, metadata, addedAt)
        }

        return StoredMidi(
            file = midiFile,
            videoUrl = stableUrl,
            metadata = metadata,
            isDeleted = false,
            deletedAt = 0L,
            cloudFileId = "",
            addedAt = addedAt
        )
    }

    private fun getOriginalFileName(context: Context, uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index != -1) {
                            result = cursor.getString(index)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        if (result == null) {
            result = uri.path?.substringAfterLast('/')
        }
        return result ?: "imported.mid"
    }
}

/**
 * The date a local song and its cloud copy should both carry: the earliest one known. Taking the minimum
 * makes devices that disagree (older versions dated a downloaded song by its download) converge.
 * [cloudAddedAt] is 0 for copies uploaded before the date was synced; their Drive creation time stands in.
 */
fun settleAddedAt(localAddedAt: Long, cloudAddedAt: Long, cloudCreatedTime: Long): Long =
    listOf(localAddedAt, cloudAddedAt.takeIf { it > 0L } ?: cloudCreatedTime)
        .filter { it > 0L }
        .minOrNull() ?: localAddedAt
