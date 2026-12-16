package com.lumenchord.pianoweave.sheet

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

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
 *
 * Entries are gzip-compressed (a score is about a tenth of its JSON then), so the sheet music of every level of a
 * whole library fits ([hasRoomToPrefetch]); entries an older version wrote uncompressed are still read.
 */
class SheetMusicStore(
    private val dir: File,
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxTotalBytes: Long = MAX_TOTAL_BYTES
) {

    /**
     * What is kept of a level: its score (the server's JSON, chart included), the MusicXML export, the chord chart
     * on its own ([ChordCharts]: so a device can tell, without reading the score, that it has one), and the memory
     * that the server made the score without a chart ([ChordCharts.NO_CHART]'s time), or which newer answer was seen
     * ([MusicVersions]).
     */
    enum class Kind(val extension: String) { SCORE("score"), MUSICXML("musicxml"), CHART("chart"), NO_CHART("nochart"), SEEN("seen") }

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
            val packed = gzip(data)
            FileOutputStream(temp).use { out ->
                out.write(header(kind, packed, MAGIC))
                out.write(packed)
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

    /** Whether an entry is there, unchecked: for deciding what to make ahead, not for drawing. */
    fun contains(key: String, kind: Kind): Boolean = isKey(key) && fileFor(key, kind).isFile

    /**
     * Whether sheet music made ahead of need may still be added: under three quarters of the entries and bytes, so
     * what is made ahead never evicts what was (it would be made again, and evicted again, at every start).
     */
    fun hasRoomToPrefetch(): Boolean {
        val entries = dir.listFiles()?.filter { TEMP_MARKER !in it.name && it.isFile } ?: return true
        return entries.size < maxEntries * 3 / 4 && entries.sumOf { it.length() } < maxTotalBytes * 3 / 4
    }

    /** Makes [key]'s entries the newest: the last to leave when the store is full. */
    fun touch(key: String) {
        if (isKey(key)) Kind.entries.forEach { kind -> fileFor(key, kind).let { if (it.isFile) it.setLastModified(System.currentTimeMillis()) } }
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
        var count = entries.size
        var total = entries.sumOf { it.length() }
        for (file in entries.sortedBy { it.lastModified() }) {
            if (count <= maxEntries && total <= maxTotalBytes) break
            total -= file.length()
            count--
            file.delete()
        }
    }

    companion object {
        /** A level keeps up to three entries (score, chart, MusicXML), and the chart is small. */
        const val MAX_ENTRIES = 4000
        const val MAX_TOTAL_BYTES = 256L * 1024 * 1024
        const val MAX_ENTRY_BYTES = 64 * 1024 * 1024
        /** Compressed contents; [PLAIN_MAGIC]: as they are, as older versions wrote them. */
        private const val MAGIC = "PWSHEET2"
        private const val PLAIN_MAGIC = "PWSHEET1"
        private const val HEADER_LIMIT = 200
        private const val TEMP_MARKER = ".tmp-"
        private const val STALE_TEMP_MS = 10L * 60 * 1000

        /**
         * The key of a song's MIDI bytes: their SHA-256, in hex, with the server's engraving [REVISION] in front, so
         * sheet music written by an older server (choppier rhythms, MusicXML without beams or its credit) is fetched
         * anew; the old entries are never read again and leave as the budget needs room.
         */
        fun keyFor(midi: ByteArray): String = sha256(REVISION.toByteArray(Charsets.US_ASCII) + midi)

        /** Raised when the server writes the same MIDI file's sheet music differently; also the version of sheets in Drive. */
        const val ENGRAVING = 3
        private const val REVISION = "engraving $ENGRAVING\n"

        private fun isKey(key: String) = key.length == 64 && key.all { it in '0'..'9' || it in 'a'..'f' }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        internal fun header(kind: Kind, data: ByteArray, magic: String): ByteArray =
            "$magic ${kind.extension} ${data.size} ${sha256(data)}\n".toByteArray(Charsets.US_ASCII)

        private fun gzip(data: ByteArray): ByteArray =
            ByteArrayOutputStream(data.size / 8 + 64).also { out -> GZIPOutputStream(out).use { it.write(data) } }.toByteArray()

        /** [packed] unpacked, or null if it is damaged or unpacks to more than [MAX_ENTRY_BYTES]. */
        private fun gunzip(packed: ByteArray): ByteArray? = try {
            GZIPInputStream(ByteArrayInputStream(packed)).use { input ->
                val out = ByteArrayOutputStream(packed.size * 8)
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > MAX_ENTRY_BYTES) return null
                }
                out.toByteArray()
            }
        } catch (e: IOException) {
            null
        }

        /** The contents of an entry if its header is whole and matches them exactly, else null. */
        internal fun verified(bytes: ByteArray, kind: Kind): ByteArray? {
            val newline = bytes.indexOfFirst { it == '\n'.code.toByte() }.takeIf { it in 1..HEADER_LIMIT } ?: return null
            val parts = String(bytes, 0, newline, Charsets.US_ASCII).split(' ')
            if (parts.size != 4 || (parts[0] != MAGIC && parts[0] != PLAIN_MAGIC) || parts[1] != kind.extension) return null
            val length = parts[2].toIntOrNull() ?: return null
            if (length < 0 || newline + 1 + length != bytes.size) return null
            val payload = bytes.copyOfRange(newline + 1, bytes.size)
            if (sha256(payload) != parts[3]) return null
            return if (parts[0] == MAGIC) gunzip(payload) else payload
        }
    }
}
