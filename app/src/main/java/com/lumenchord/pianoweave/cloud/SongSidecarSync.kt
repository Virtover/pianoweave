package com.lumenchord.pianoweave.cloud

import android.content.Context
import android.util.Log
import com.lumenchord.pianoweave.api.GoogleDriveApiFactory
import com.lumenchord.pianoweave.auth.GoogleAuthManager
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.sheet.MusicVersionSidecars
import com.lumenchord.pianoweave.sheet.SheetMusicStore
import com.lumenchord.pianoweave.sheet.SongFileStore
import com.lumenchord.pianoweave.sheet.chordEditSidecars
import com.lumenchord.pianoweave.sheet.lyricEditSidecars
import com.lumenchord.pianoweave.sheet.musicChoiceSidecars
import com.lumenchord.pianoweave.sheet.songLyricsSidecars
import com.lumenchord.pianoweave.sheet.sectionLayoutSidecars
import com.lumenchord.pianoweave.sheet.SheetSidecars
import com.lumenchord.pianoweave.util.AppPrefs
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** The app's sheet music store; not backed up, as it is only a copy that the server or Drive gives again. */
internal fun sheetMusicStore(context: Context) = SheetMusicStore(File(context.noBackupFilesDir, "sheet_music"))

/** What the user made of each song (section layouts, chord edits): theirs, not a copy (Drive keeps them too, with the song). */
internal fun sectionLayouts(context: Context) = sectionLayoutSidecars(SongFileStore(File(context.filesDir, "section_layouts")))
internal fun chordEdits(context: Context) = chordEditSidecars(SongFileStore(File(context.filesDir, "chord_edits")))
internal fun lyricEdits(context: Context) = lyricEditSidecars(SongFileStore(File(context.filesDir, "lyric_edits")))
/** Which version of each song's sheet music and chords is shown, as the user chose. */
internal fun musicChoices(context: Context) = musicChoiceSidecars(SongFileStore(File(context.filesDir, "music_choices")))
internal fun songLyrics(context: Context) = songLyricsSidecars(SongFileStore(File(context.filesDir, "song_lyrics")))

/**
 * Song sidecars ([SongSidecars]) between this device and Drive: what a sync, a download and an upload of a song do with
 * them. Every call runs under [GoogleDriveManager.libraryMutex] (the caller holds it), and none fails the song itself:
 * a sidecar that can't be had now comes at a later sync, or from the server as before.
 */
object SongSidecarSync {

    private const val TAG = "SongSidecars"
    /** A song's file with every level and its sidecars; anything larger is no song the app made. */
    private const val MAX_DRIVE_FILE_BYTES = 16L * 1024 * 1024 + SongSidecars.MAX_PACKED_BYTES + 64 * 1024

    private val gson = Gson()

    /** Goes up each time sidecars from Drive are kept here: an open song reads its music and edits again. */
    @Volatile var taken = 0L
        private set
    @Volatile private var stateStore: SidecarStateStore? = null

    /** Changed with every kind that joins [sources], so the songs whose new kind an older version passed over are read again. */
    private const val KINDS = "sheet,sections,chords,lyrics,versions"

    /** Every kind of sidecar this version keeps. A new kind joins here, and in [KINDS]. */
    fun sources(context: Context): List<SidecarSource> =
        sheetMusicStore(context).let { store ->
            val sheets = SheetSidecars(store)
            val choices = musicChoices(context)
            // What only the user can make first: it is never left out for want of room
            listOf(choices, sectionLayouts(context), chordEdits(context), lyricEdits(context), songLyrics(context), sheets, MusicVersionSidecars(store, sheets, choices))
        }

    fun states(context: Context): SidecarStateStore = stateStore ?: synchronized(this) {
        stateStore ?: SidecarStateStore(File(context.noBackupFilesDir, "song_sidecars.json"), KINDS).also { stateStore = it }
    }

    /** A sidecar was stored here (sheet music made): the next return to the app syncs it up. */
    fun markChanged(context: Context) {
        val prefs = AppPrefs.get(context)
        if (!prefs.getBoolean(AppPrefs.SONG_SIDECARS_CHANGED, false)) prefs.edit().putBoolean(AppPrefs.SONG_SIDECARS_CHANGED, true).apply()
    }

    fun isChanged(context: Context) = AppPrefs.get(context).getBoolean(AppPrefs.SONG_SIDECARS_CHANGED, false)

    fun clearChanged(context: Context) = AppPrefs.get(context).edit().putBoolean(AppPrefs.SONG_SIDECARS_CHANGED, false).apply()

    private fun localIds(sources: List<SidecarSource>, song: SongContent) = sources.flatMap { it.ids(song) }

    /** Whether Drive holds sidecars of [song] this device hasn't taken: then they are asked of Drive before the server. */
    fun hasUntaken(context: Context, cloud: CloudMidi): Boolean =
        SongSidecars.hasUntaken(cloud.sidecarDigest, states(context).get(cloud.id))

    /** [song]'s Drive file as uploaded: its MIDI file and this device's sidecars, with the appProperties naming them. */
    class Upload(val bytes: ByteArray, val appProperties: Map<String, String>, val digest: String?, val localDigest: String?)

    fun upload(context: Context, song: StoredMidi): Upload {
        val content = SongContent(song.file)
        val sources = sources(context)
        val sidecars = runCatching { SongSidecars.bounded(sources.flatMap { it.read(content) }) }.getOrDefault(emptyList())
        val digest = SongSidecars.digest(sidecars.map { it.id })
        return Upload(
            bytes = if (sidecars.isEmpty()) content.midi else SongSidecars.attach(content.midi, sidecars),
            appProperties = digest?.let { mapOf(SongSidecars.DRIVE_PROPERTY to it) }.orEmpty(),
            digest = digest,
            localDigest = runCatching { SongSidecars.digest(localIds(sources, content)) }.getOrNull()
        )
    }

    /** After [upload] reached Drive as [cloudFileId]: both sides as they are now. */
    fun uploaded(context: Context, cloudFileId: String, upload: Upload) {
        states(context).put(cloudFileId, SidecarState(upload.digest, upload.localDigest))
    }

    /**
     * Takes the sidecars of a Drive file just downloaded ([split]) for the song saved at [songFile], linked to [cloud].
     * Returns how many were stored. Never throws.
     */
    fun taken(context: Context, songFile: File, cloud: CloudMidi, split: SongSidecars.Split): Int = try {
        val content = SongContent(songFile)
        val sources = sources(context)
        val stored = split.sidecars.count { sidecar ->
            sources.firstOrNull { it.owns(sidecar.kind) }?.take(content, sidecar) == SongSidecars.Taken.STORED
        }
        val localIds = localIds(sources, content)
        // Drive still lacks some of this device's (made here before): the next sync uploads them
        val local = if (SongSidecars.needsUpload(localIds, split.sidecars.map { it.id })) SongSidecars.PENDING_UPLOAD else SongSidecars.digest(localIds)
        states(context).put(cloud.id, SidecarState(cloud.sidecarDigest, local))
        if (stored > 0) { taken++; Log.i(TAG, "Took $stored sidecars of '${cloud.metadata.title}' from Drive") }
        stored
    } catch (e: Exception) {
        Log.w(TAG, "Taking sidecars of '${cloud.metadata.title}' failed", e)
        0
    }

    /**
     * Brings [song]'s sidecars and its Drive copy [cloud] together: nothing when neither side changed (no request),
     * else one download, whatever Drive has that this device lacks taken, and, with [mayUpload], one upload when
     * this device has some Drive lacks. Returns the digest Drive's copy has now.
     */
    suspend fun sync(context: Context, song: StoredMidi, cloud: CloudMidi, authHeader: String?, mayUpload: Boolean = true): Result<String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val content = SongContent(song.file)
                val sources = sources(context)
                val states = states(context)
                val local = SongSidecars.digest(localIds(sources, content))
                val state = states.get(cloud.id)
                if (!SongSidecars.needsTransfer(cloud.sidecarDigest, local, state)) {
                    if (cloud.sidecarDigest == local) states.put(cloud.id, SidecarState(local, local))
                    return@runCatching cloud.sidecarDigest
                }
                val split = SongSidecars.split(download(context, cloud.id, authHeader))
                if (!split.midi.contentEquals(content.midi)) {
                    // Other notes than this device's: the song's own sync settles that first; until either side changes, nothing more
                    Log.i(TAG, "'${cloud.metadata.title}' differs from its Drive copy; sidecars left alone")
                    states.put(cloud.id, SidecarState(cloud.sidecarDigest, local))
                    return@runCatching cloud.sidecarDigest
                }
                val stale = mutableSetOf<String>()
                var stored = 0
                for (sidecar in split.sidecars) {
                    when (sources.firstOrNull { it.owns(sidecar.kind) }?.take(content, sidecar)) {
                        SongSidecars.Taken.STORED -> stored++
                        SongSidecars.Taken.STALE -> stale += sidecar.id
                        else -> Unit
                    }
                }
                if (stored > 0) { taken++; Log.i(TAG, "Took $stored sidecars of '${cloud.metadata.title}' from Drive") }
                val localIds = localIds(sources, content)
                var drive = cloud.sidecarDigest
                if (SongSidecars.needsUpload(localIds, split.sidecars.map { it.id })) {
                    if (!mayUpload) {
                        // Drive's are taken (not asked again on opening); the next sync uploads this device's
                        states.put(cloud.id, SidecarState(drive, SongSidecars.PENDING_UPLOAD))
                        return@runCatching drive
                    }
                    val union = SongSidecars.union(sources.flatMap { it.read(content) }, split.sidecars) { it.id in stale }
                    drive = SongSidecars.digest(union.map { it.id })
                    replaceContent(context, cloud.id, SongSidecars.attach(split.midi, union), drive, authHeader)
                    Log.i(TAG, "Uploaded ${union.size} sidecars of '${cloud.metadata.title}'")
                }
                states.put(cloud.id, SidecarState(drive, SongSidecars.digest(localIds)))
                drive
            }.onFailure { Log.w(TAG, "Sidecars of '${cloud.metadata.title}' not synced", it) }
        }

    /** The Drive file [fileId], read up to [MAX_DRIVE_FILE_BYTES]. */
    internal suspend fun download(context: Context, fileId: String, authHeader: String?): ByteArray =
        GoogleAuthManager.executeWithAuthRetry(context, authHeader) { header ->
            GoogleDriveApiFactory.api.downloadFile(fileId = fileId, authHeader = header).use { body ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() > MAX_DRIVE_FILE_BYTES) throw IOException("Drive file too large")
                    }
                }
                out.toByteArray().also { if (it.isEmpty()) throw IOException("Downloaded file from cloud is empty") }
            }
        }

    /** The song file's new content and the digest naming its sidecars, in one request. */
    private suspend fun replaceContent(context: Context, fileId: String, bytes: ByteArray, digest: String?, authHeader: String?) {
        val metadata = gson.toJson(mapOf("appProperties" to mapOf(SongSidecars.DRIVE_PROPERTY to digest)))
        GoogleAuthManager.executeWithAuthRetry(context, authHeader) { header ->
            GoogleDriveApiFactory.api.updateFile(
                fileId = fileId,
                authHeader = header,
                body = MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(metadata.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .addPart(bytes.toRequestBody("audio/midi".toMediaType()))
                    .build()
            )
        }
    }
}
