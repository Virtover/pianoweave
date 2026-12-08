package com.lumenchord.pianoweave.sheet

import java.io.File
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest

/**
 * Sheet music kept on the device, by the SHA-256 of the song's MIDI file: made once by the server, then drawn and
 * exported offline. Plain JVM file code, so `SheetMusicStoreTest` checks it without a device.
 *
 * Safe against a crash or a power cut at any moment:
 * - An entry is written to a temporary file, flushed to the disk ([FileOutputStream.getFD] `sync`), and only then
 *   renamed over the old one, which is atomic: a reader finds the old entry or the new one, never a mix.
 * - Every entry starts with a header holding its length and the SHA-256 of its contents, checked on every read. A
 *   file a power cut left empty or cut short (a rename can reach the disk before the data on some file systems),
 *   or one damaged later, fails the check: it is deleted and made again, never drawn.
 * - Temporary files a crash left behind are removed by the next write.
 * The cache is only a copy (the server makes it again), so losing an entry costs one request, nothing more.
 */
class SheetMusicStore(private val dir: File, private val maxEntries: Int = MAX_ENTRIES) {

    enum class Kind(val extension: String) { SCORE("score"), MUSICXML("musicxml") }

    /** The bytes stored for [key], or null when there are none or they fail the checks (then they're deleted). */
    fun read(key: String, kind: Kind): ByteArray? {
        if (!isKey(key)) return null
        val file = fileFor(key, kind)
        val bytes = try {
            if (!file.isFile || file.length() > MAX_ENTRY_BYTES + HEADER_LIMIT) {
                if (file.exists()) file.delete()
                return null
            }
            file.readBytes()
        } catch (e: Exception) {
            return null
        }
        val payload = verified(bytes, kind)
        if (payload == null) {
            file.delete()
            return null
        }
        return payload
    }

    /** Stores [data] for [key], replacing what was there. Throws on a full disk or other I/O failure (the old entry stays). */
    fun write(key: String, kind: Kind, data: ByteArray) {
        require(isKey(key)) { "Not a key" }
        require(data.size <= MAX_ENTRY_BYTES) { "Too large to keep" }
        dir.mkdirs()
        removeStaleTemps()
        val target = fileFor(key, kind)
        val temp = File(dir, target.name + TEMP_MARKER + System.nanoTime())
        try {
            FileOutputStream(temp).use { out ->
                out.write(header(kind, data))
                out.write(data)
                out.flush()
                // On the disk before the rename makes it the entry
                out.fd.sync()
            }
            beforeCommit?.invoke(temp)
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            syncDirectory()
        } finally {
            temp.delete()
        }
        evictOldest()
    }

    fun delete(key: String) {
        if (!isKey(key)) return
        Kind.entries.forEach { fileFor(key, it).delete() }
    }

    /** For tests: runs between the synced write and the rename, to stop there as a crash would. */
    internal var beforeCommit: ((File) -> Unit)? = null

    private fun fileFor(key: String, kind: Kind) = File(dir, "$key.${kind.extension}")

    /** The rename itself is in the directory: sync it too, where the platform allows opening a directory. */
    private fun syncDirectory() {
        try {
            FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (_: Exception) {
            // Not possible on every platform; the checksum still catches what a lost rename leaves
        }
    }

    private fun removeStaleTemps() {
        val now = System.currentTimeMillis()
        dir.listFiles()
            ?.filter { TEMP_MARKER in it.name && now - it.lastModified() > STALE_TEMP_MS }
            ?.forEach { it.delete() }
    }

    private fun evictOldest() {
        val entries = dir.listFiles()?.filter { TEMP_MARKER !in it.name && it.isFile } ?: return
        if (entries.size <= maxEntries) return
        entries.sortedBy { it.lastModified() }.take(entries.size - maxEntries).forEach { it.delete() }
    }

    companion object {
        const val MAX_ENTRIES = 120
        const val MAX_ENTRY_BYTES = 64 * 1024 * 1024
        private const val MAGIC = "PWSHEET1"
        private const val HEADER_LIMIT = 200
        private const val TEMP_MARKER = ".tmp-"
        private const val STALE_TEMP_MS = 10L * 60 * 1000

        /** The key of a song's MIDI bytes: their SHA-256, in hex. */
        fun keyFor(midi: ByteArray): String = sha256(midi)

        private fun isKey(key: String) = key.length == 64 && key.all { it in '0'..'9' || it in 'a'..'f' }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun header(kind: Kind, data: ByteArray): ByteArray =
            "$MAGIC ${kind.extension} ${data.size} ${sha256(data)}\n".toByteArray(Charsets.US_ASCII)

        /** The contents of an entry if its header is whole and matches them exactly, else null. */
        internal fun verified(bytes: ByteArray, kind: Kind): ByteArray? {
            val newline = bytes.indexOfFirst { it == '\n'.code.toByte() }.takeIf { it in 1..HEADER_LIMIT } ?: return null
            val parts = String(bytes, 0, newline, Charsets.US_ASCII).split(' ')
            if (parts.size != 4 || parts[0] != MAGIC || parts[1] != kind.extension) return null
            val length = parts[2].toIntOrNull() ?: return null
            if (length < 0 || newline + 1 + length != bytes.size) return null
            val payload = bytes.copyOfRange(newline + 1, bytes.size)
            return payload.takeIf { sha256(it) == parts[3] }
        }
    }
}
