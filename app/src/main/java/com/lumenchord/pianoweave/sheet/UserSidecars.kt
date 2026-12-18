package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SidecarSource
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Small files of what the user made of a song (its section layout, its chord edits), one per song, named by the
 * song's [songKey]: the SHA-256 of its MIDI file (all its levels, no sidecars), the same on every device. Written to a
 * temporary file and renamed, so a crash leaves the old contents or the new.
 */
class SongFileStore(private val dir: File) {

    fun read(songKey: String): String? {
        val file = fileFor(songKey) ?: return null
        if (!file.isFile || file.length() > MAX_FILE_BYTES) return null
        return runCatching { file.readText() }.getOrNull()
    }

    /** Keeps [text] for [songKey]. Throws on I/O failure (the old file stays). */
    fun write(songKey: String, text: String) {
        val file = fileFor(songKey) ?: return
        dir.mkdirs()
        removeStaleTemps()
        val temp = File(dir, file.name + ".tmp-" + System.nanoTime())
        try {
            FileOutputStream(temp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun delete(songKey: String) {
        fileFor(songKey)?.delete()
    }

    /** Temporary files a crash or a power cut left behind (a write never finished), once nothing can be writing them. */
    private fun removeStaleTemps() {
        val now = System.currentTimeMillis()
        dir.listFiles()?.filter { ".tmp-" in it.name && now - it.lastModified() > STALE_TEMP_MS }?.forEach { it.delete() }
    }

    private fun fileFor(songKey: String) =
        if (songKey.length == 64 && songKey.all { it in '0'..'9' || it in 'a'..'f' }) File(dir, "$songKey.json") else null

    companion object {
        private const val MAX_FILE_BYTES = 1024 * 1024
        private const val STALE_TEMP_MS = 10L * 60 * 1000

        /** The key of a song's MIDI file as stored on the device (no sidecars: [SongSidecars.strip]). */
        fun songKey(midi: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(midi).joinToString("") { "%02x".format(it) }

        /** Hashing every song is the slow part of a sync: kept per file for the app's run. */
        private val keyCache = HashMap<String, String>()

        fun keyOf(song: SongContent): String {
            if (song.cacheKey.isNotEmpty()) synchronized(keyCache) { keyCache[song.cacheKey] }?.let { return it }
            val key = songKey(song.midi)
            if (song.cacheKey.isNotEmpty()) synchronized(keyCache) {
                if (keyCache.size > 4096) keyCache.clear()
                keyCache[song.cacheKey] = key
            }
            return key
        }
    }
}

/**
 * Something the user made of a song as a song sidecar ([SongSidecars]): a kind of its own ([kind], one per song,
 * versioned by its contents), so nothing the server makes replaces it. Taking Drive's merges it into this device's
 * ([merge]); what is uploaded next is that merge, so both devices end with the same. One written by a newer version
 * ([isNewer]) stays in Drive untouched.
 */
class UserSidecars<T : Any>(
    private val store: SongFileStore,
    private val kind: String,
    private val parse: (String) -> T?,
    private val isNewer: (String) -> Boolean,
    private val merge: (ours: T, theirs: T) -> T,
    private val json: (T) -> String,
    private val version: (T) -> String,
    private val updatedAt: (T) -> Long
) : SidecarSource {

    fun read(songKey: String): T? = store.read(songKey)?.let(parse)

    fun write(songKey: String, value: T) = store.write(songKey, json(value))

    override fun owns(kind: String) = kind == this.kind

    override fun ids(song: SongContent): List<String> =
        listOfNotNull(read(SongFileStore.keyOf(song))?.let { "$kind/$NAME/${version(it)}" })

    override fun read(song: SongContent): List<SongSidecar> {
        val value = read(SongFileStore.keyOf(song)) ?: return emptyList()
        return listOf(SongSidecar.of(kind, NAME, version(value), updatedAt(value), json(value).toByteArray(Charsets.UTF_8)))
    }

    override fun take(song: SongContent, sidecar: SongSidecar): SongSidecars.Taken {
        if (sidecar.kind != kind || sidecar.name != NAME) return SongSidecars.Taken.FOREIGN
        val text = sidecar.unpack()?.toString(Charsets.UTF_8) ?: return SongSidecars.Taken.STALE
        val theirs = parse(text) ?: return if (isNewer(text)) SongSidecars.Taken.FOREIGN else SongSidecars.Taken.STALE
        val key = SongFileStore.keyOf(song)
        val ours = read(key)
        val merged = ours?.let { merge(it, theirs) } ?: theirs
        if (ours != null && json(merged) == json(ours)) return SongSidecars.Taken.HELD
        return try {
            write(key, merged)
            SongSidecars.Taken.STORED
        } catch (e: Exception) {
            SongSidecars.Taken.FOREIGN
        }
    }

    companion object {
        /** One per song: the song's file is what names it. */
        const val NAME = "song"
    }
}
