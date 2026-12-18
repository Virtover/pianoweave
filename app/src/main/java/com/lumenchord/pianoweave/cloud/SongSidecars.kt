package com.lumenchord.pianoweave.cloud

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * One file that belongs to a song and travels with it through Drive: a level's sheet music and chord chart, or the
 * sections the user made ([com.lumenchord.pianoweave.sheet.SectionLayoutSidecars]). [kind] says what it is and which [SidecarSource] reads it, [name] which one
 * of the song's (a sheet's store key), [version] which revision of it ([id] changes with it). Kept gzip-compressed
 * ([packed]), as it travels.
 */
class SongSidecar(
    val kind: String,
    val name: String,
    val version: String,
    /** When this device or another stored it; decides between two edits of something the user writes. */
    val updatedAt: Long,
    val packed: ByteArray
) {
    val id: String get() = "$kind/$name/$version"

    /** The contents, or null if they are damaged or unpack past [SongSidecars.MAX_UNPACKED_BYTES]. */
    fun unpack(): ByteArray? = SongSidecars.gunzip(packed)

    companion object {
        fun of(kind: String, name: String, version: String, updatedAt: Long, data: ByteArray) =
            SongSidecar(kind, name, version, updatedAt, SongSidecars.gzip(data))
    }
}

/** A song's MIDI file as a [SidecarSource] sees it: its bytes without sidecars, read once and only when asked for. */
class SongContent(private val file: File?, bytes: ByteArray? = null) {
    /** Same file, same contents, as far as caches go: its path, length and time of change. */
    val cacheKey: String = file?.let { "${it.absolutePath}:${it.length()}:${it.lastModified()}" } ?: ""
    val midi: ByteArray by lazy { SongSidecars.strip(bytes ?: file!!.readBytes()) }
}

/**
 * Something that keeps one kind (or several) of song sidecar on this device ([com.lumenchord.pianoweave.sheet.SheetSidecars]).
 * Something the user writes must be a kind of its own, never one a source makes again from the song: then nothing
 * made can replace it ([SongSidecars.union] keeps one entry per kind and name, this device's after it took Drive's).
 */
interface SidecarSource {
    fun owns(kind: String): Boolean

    /** The [SongSidecar.id]s this device holds for [song]: cheap, no contents read (a sync works this out for every song). */
    fun ids(song: SongContent): List<String>

    /** What this device holds for [song], with contents; one that fails its checks is left out. */
    fun read(song: SongContent): List<SongSidecar>

    /** Takes [sidecar] of [song] from Drive: checked as the server's answers are, then stored. */
    fun take(song: SongContent, sidecar: SongSidecar): SongSidecars.Taken
}

/**
 * Song sidecars in Drive. A song is one Drive file ([LibrarySyncRules]), and so are its sidecars: they ride in that file
 * after the MIDI, as chunks of a type of our own (`PWsc`) that every MIDI reader skips, as the difficulty levels' chunks
 * do ([com.lumenchord.pianoweave.midi.MidiVariants]). So they come with the song, go with its deletion (on any device,
 * any version), and a song replaced by a newer copy (a new Drive file) never keeps the old one's. Older app versions
 * list every file in the app folder as a song and delete the empty ones (a folder), so a file or folder of their own
 * would reach them as a song or be deleted by them; inside the song's file they are skipped, as the levels were.
 *
 * The local MIDI file never holds them ([strip] before saving, so a level's hash, the sheet store's key, is the same on
 * every device). The Drive file's appProperties carry [digest] of its sidecars' ids, so a sync sees from one listing
 * which songs changed, and downloads nothing for the rest ([needsTransfer]).
 *
 * Chunk payload: format (1 byte), kind, name, version (each a length byte and ASCII), updatedAt (8 bytes), gzip data.
 */
object SongSidecars {

    /** The appProperties key of [digest]. */
    const val DRIVE_PROPERTY = "pwSidecars"

    /** [SidecarState.local] of a song whose Drive sidecars were taken but whose own still wait for an upload: never a digest. */
    const val PENDING_UPLOAD = "pending-upload"

    const val MAX_ENTRIES = 64
    /** Kinds the app can make again from what it keeps (MusicXML, from the score shown): the first left out of a full file. */
    val REMADE_KINDS = setOf("sheet-musicxml")
    /** All of one song's, compressed: older versions download them with the song and keep them in its file. */
    const val MAX_PACKED_BYTES = 2 * 1024 * 1024
    const val MAX_UNPACKED_BYTES = 16 * 1024 * 1024

    private const val CHUNK = 0x50577363 // "PWsc"
    private const val HEADER_CHUNK = 0x4D546864 // "MThd"
    private const val FORMAT = 1
    private val FIELD = Regex("[A-Za-z0-9._:-]{1,100}")

    class Split(val midi: ByteArray, val sidecars: List<SongSidecar>)

    /** What a [SidecarSource] did with a sidecar from Drive. */
    enum class Taken {
        /** Checked and kept on this device. */
        STORED,
        /** This device has it already. */
        HELD,
        /** For other contents or an older revision, or damaged: not kept, and left out of the next upload. */
        STALE,
        /** Not for this version (a newer one wrote it, or the disk is full): not kept, but stays in Drive. */
        FOREIGN
    }

    /** [bytes] (a Drive file) as the song's MIDI and its sidecars. Damaged entries and those past the limits are left out. */
    fun split(bytes: ByteArray): Split {
        val chunks = chunksOf(bytes) ?: return Split(bytes, emptyList())
        val ours = chunks.filter { it.type == CHUNK }
        if (ours.isEmpty()) return Split(bytes, emptyList())
        val sidecars = mutableListOf<SongSidecar>()
        var total = 0
        for (chunk in ours) {
            val sidecar = decode(bytes, chunk) ?: continue
            if (sidecars.size >= MAX_ENTRIES || total + sidecar.packed.size > MAX_PACKED_BYTES) break
            if (sidecars.any { it.id == sidecar.id }) continue
            sidecars += sidecar
            total += sidecar.packed.size
        }
        return Split(without(bytes, chunks), sidecars)
    }

    /** [bytes] without sidecars; the same array when there are none (an older version may have kept a Drive file whole). */
    fun strip(bytes: ByteArray): ByteArray {
        val chunks = chunksOf(bytes) ?: return bytes
        return if (chunks.none { it.type == CHUNK }) bytes else without(bytes, chunks)
    }

    /** The Drive file of [midi] with [sidecars] (any it held replaced), within the limits: what doesn't fit is left out. */
    fun attach(midi: ByteArray, sidecars: List<SongSidecar>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(strip(midi))
        for (sidecar in bounded(sidecars)) {
            val payload = ByteArrayOutputStream()
            payload.write(FORMAT)
            listOf(sidecar.kind, sidecar.name, sidecar.version).forEach { field ->
                val ascii = field.toByteArray(Charsets.US_ASCII)
                payload.write(ascii.size)
                payload.write(ascii)
            }
            payload.write(ByteBuffer.allocate(8).putLong(sidecar.updatedAt).array())
            payload.write(sidecar.packed)
            out.write(ByteBuffer.allocate(8).putInt(CHUNK).putInt(payload.size()).array())
            payload.writeTo(out)
        }
        return out.toByteArray()
    }

    /** The ones of [sidecars] that [attach] writes: well-formed, once each, in order until a limit is reached. */
    fun bounded(sidecars: List<SongSidecar>): List<SongSidecar> {
        val kept = mutableListOf<SongSidecar>()
        var total = 0
        // Copies the app can make again itself go last, so a full file leaves out those first
        for (sidecar in sidecars.sortedBy { it.kind in REMADE_KINDS }) {
            if (!isField(sidecar.kind) || !isField(sidecar.name) || (sidecar.version.isNotEmpty() && !isField(sidecar.version))) continue
            if (kept.size >= MAX_ENTRIES || kept.any { it.id == sidecar.id }) continue
            if (total + sidecar.packed.size > MAX_PACKED_BYTES) continue
            kept += sidecar
            total += sidecar.packed.size
        }
        return kept
    }

    /** The Drive property naming a set of sidecars, the same on every device; null for none. */
    fun digest(ids: Collection<String>): String? {
        if (ids.isEmpty()) return null
        val text = ids.toSortedSet().joinToString("\n")
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .take(16).joinToString("") { "%02x".format(it) }
    }

    /**
     * Whether a song's sidecars need its Drive file downloaded: Drive's set ([drive], from the listing) and this
     * device's ([local]) differ, and not as they did when they were last brought together ([state]). A set that differs
     * for good (Drive holds a newer version's sidecars, or this device dropped some from its cache) costs one download,
     * then nothing until either side changes.
     */
    fun needsTransfer(drive: String?, local: String?, state: SidecarState?): Boolean =
        drive != local && state != SidecarState(drive, local)

    /** Whether Drive holds sidecars of the song that this device hasn't taken yet: worth a download before asking the server. */
    fun hasUntaken(drive: String?, state: SidecarState?): Boolean = drive != null && drive != state?.drive

    /** Whether this device holds sidecars that Drive's copy lacks: only then is the song's file uploaded again. */
    fun needsUpload(localIds: Collection<String>, driveIds: Collection<String>): Boolean = !driveIds.containsAll(localIds)

    /**
     * What a song's Drive file holds after an upload: this device's sidecars (which already took Drive's, so the newer
     * of two edits), then Drive's others that are still good, for this version or a newer one ([isStale] false), so a
     * device never removes what it can't read. One per kind and name.
     */
    fun union(local: List<SongSidecar>, drive: List<SongSidecar>, isStale: (SongSidecar) -> Boolean): List<SongSidecar> {
        val held = local.map { it.kind to it.name }.toSet()
        return bounded(local + drive.filter { (it.kind to it.name) !in held && !isStale(it) })
    }

    private fun isField(value: String) = FIELD.matches(value)

    private class Chunk(val type: Int, val start: Int, val length: Int)

    private fun decode(bytes: ByteArray, chunk: Chunk): SongSidecar? {
        val buffer = ByteBuffer.wrap(bytes, chunk.start, chunk.length)
        return try {
            if (buffer.get().toInt() != FORMAT) return null
            val fields = List(3) {
                val length = buffer.get().toInt() and 0xFF
                ByteArray(length).also { buffer.get(it) }.toString(Charsets.US_ASCII)
            }
            if (!isField(fields[0]) || !isField(fields[1]) || (fields[2].isNotEmpty() && !isField(fields[2]))) return null
            val updatedAt = buffer.getLong()
            val packed = ByteArray(buffer.remaining()).also { buffer.get(it) }
            if (packed.isEmpty()) null else SongSidecar(fields[0], fields[1], fields[2], updatedAt, packed)
        } catch (e: RuntimeException) {
            // Runs past the chunk: a damaged entry, left out
            null
        }
    }

    private fun without(bytes: ByteArray, chunks: List<Chunk>): ByteArray {
        val out = ByteArrayOutputStream(bytes.size)
        for (chunk in chunks) if (chunk.type != CHUNK) out.write(bytes, chunk.start - 8, chunk.length + 8)
        return out.toByteArray()
    }

    /** Every chunk of an SMF file, or null if it isn't one or a chunk runs past the end (then it is left as it is). */
    private fun chunksOf(bytes: ByteArray): List<Chunk>? {
        val buffer = ByteBuffer.wrap(bytes)
        if (bytes.size < 14 || buffer.getInt(0) != HEADER_CHUNK) return null
        val chunks = mutableListOf<Chunk>()
        var at = 0
        while (at + 8 <= bytes.size) {
            val length = buffer.getInt(at + 4)
            if (length < 0 || at + 8 + length > bytes.size) return null
            chunks += Chunk(buffer.getInt(at), at + 8, length)
            at += 8 + length
        }
        return if (at == bytes.size) chunks else null
    }

    internal fun gzip(data: ByteArray): ByteArray =
        ByteArrayOutputStream(data.size / 8 + 64).also { out -> GZIPOutputStream(out).use { it.write(data) } }.toByteArray()

    internal fun gunzip(packed: ByteArray): ByteArray? = try {
        GZIPInputStream(ByteArrayInputStream(packed)).use { input ->
            val out = ByteArrayOutputStream(packed.size * 4)
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > MAX_UNPACKED_BYTES) return null
            }
            out.toByteArray()
        }
    } catch (e: IOException) {
        null
    }
}

/** A song's sidecar digests, Drive's and this device's, as they were when last brought together. */
data class SidecarState(val drive: String?, val local: String?)
