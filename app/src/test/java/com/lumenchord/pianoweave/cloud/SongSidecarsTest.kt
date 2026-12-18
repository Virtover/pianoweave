package com.lumenchord.pianoweave.cloud

import com.lumenchord.pianoweave.api.placeholderMetadata
import com.lumenchord.pianoweave.midi.MidiVariants
import com.lumenchord.pianoweave.midi.StoredMidi
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import kotlin.random.Random

/**
 * Song sidecars in a song's Drive file: they come back exactly, the MIDI around them is untouched for every reader
 * (older app versions included), damaged or oversized ones are left out, and the rules that decide when a song's file
 * is downloaded or uploaded again cost nothing while neither side changed.
 */
class SongSidecarsTest {

    private fun sidecar(name: String, data: ByteArray = name.toByteArray(), kind: String = "sheet-score", version: String = "3") =
        SongSidecar.of(kind, name, version, 1_000L, data)

    @Test
    fun sidecarsComeBackExactlyAndTheMidiIsUntouched() {
        val data = Random(3).nextBytes(50_000)
        val file = SongSidecars.attach(PLAIN, listOf(sidecar("a", data), sidecar("b", kind = "sheet-musicxml")))
        val split = SongSidecars.split(file)
        assertArrayEquals(PLAIN, split.midi)
        assertEquals(listOf("sheet-score/a/3", "sheet-musicxml/b/3"), split.sidecars.map { it.id })
        assertArrayEquals(data, split.sidecars[0].unpack())
        assertEquals(1_000L, split.sidecars[0].updatedAt)
        // The MIDI as it was, so a level's hash (the sheet store's key) is the same on every device
        assertArrayEquals(PLAIN, SongSidecars.strip(file))
        assertArrayEquals(PLAIN, MidiVariants.extract(file, null))
    }

    @Test
    fun attachingAgainReplacesTheOldOnes() {
        val once = SongSidecars.attach(PLAIN, listOf(sidecar("a")))
        val twice = SongSidecars.attach(once, listOf(sidecar("b")))
        assertEquals(listOf("sheet-score/b/3"), SongSidecars.split(twice).sidecars.map { it.id })
        assertArrayEquals(PLAIN, SongSidecars.split(twice).midi)
    }

    @Test
    fun aFileWithoutSidecarsIsLeftAsItIs() {
        assertSame(PLAIN, SongSidecars.strip(PLAIN))
        assertSame(PLAIN, SongSidecars.split(PLAIN).midi)
        val notMidi = "not a midi file".toByteArray()
        assertSame(notMidi, SongSidecars.strip(notMidi))
        assertTrue(SongSidecars.split(notMidi).sidecars.isEmpty())
    }

    @Test
    fun olderVersionsReadTheSongAsBefore() {
        // An ensemble song: every level in one file; an older version sees the levels and the primary as before
        val bundle = MidiVariants.bundle(mapOf(MidiVariants.FULL to PLAIN, MidiVariants.EASY to midi(2)))
        val drive = SongSidecars.attach(bundle, listOf(sidecar("x", Random(1).nextBytes(4_000))))
        val levels = MidiVariants.read(drive)
        assertEquals(listOf(MidiVariants.FULL, MidiVariants.EASY), levels.keys.toList())
        assertArrayEquals(PLAIN, levels.getValue(MidiVariants.FULL))
        assertArrayEquals(midi(2), levels.getValue(MidiVariants.EASY))
        // The header still says one track, and the track comes first: a reader that stops there plays the song
        assertEquals(1, ByteBuffer.wrap(drive).getShort(10).toInt())
        assertArrayEquals(PLAIN, drive.copyOfRange(0, PLAIN.size))
        assertArrayEquals(bundle, SongSidecars.split(drive).midi)
    }

    @Test
    fun aSongIsStillOneDriveFileSoItsDeletionTakesItsSidecars() {
        // The rules see one copy per song whatever it holds: deleting it leaves no sidecar behind
        val song = StoredMidi(File("a.mid"), "https://x/a", placeholderMetadata("https://x/a"), addedAt = 10L, cloudFileId = "f1", isDeleted = true, deletedAt = 20L)
        val drive = listOf(CloudMidi("f1", "a.mid", 9_000L, 15L, "https://x/a", placeholderMetadata("https://x/a"), addedAt = 10L, sidecarDigest = "d"))
        assertEquals(listOf("f1"), LibrarySyncRules.cloudCopiesDeletedBy(song, drive).map { it.id })
    }

    @Test
    fun damagedSidecarsAreLeftOutAndTheRestKept() {
        val file = SongSidecars.attach(PLAIN, listOf(sidecar("a"), sidecar("b")))
        // The first sidecar's format byte damaged
        val firstPayload = PLAIN.size + 8
        val damaged = file.copyOf().also { it[firstPayload] = 9 }
        val split = SongSidecars.split(damaged)
        assertEquals(listOf("sheet-score/b/3"), split.sidecars.map { it.id })
        assertArrayEquals(PLAIN, split.midi)
        // Cut off: not a whole file of chunks, so it stays as it is and holds none
        val cut = file.copyOf(file.size - 3)
        assertTrue(SongSidecars.split(cut).sidecars.isEmpty())
        // Damaged packing unpacks to nothing
        assertNull(SongSidecar("k", "n", "", 0L, byteArrayOf(1, 2, 3)).unpack())
    }

    @Test
    fun randomDamageNeverThrows() {
        val file = SongSidecars.attach(PLAIN, listOf(sidecar("a", Random(5).nextBytes(3_000)), sidecar("b")))
        val random = Random(11)
        repeat(3_000) {
            val bytes = file.copyOf()
            repeat(1 + random.nextInt(4)) { bytes[random.nextInt(bytes.size)] = random.nextInt(256).toByte() }
            SongSidecars.split(bytes).sidecars.forEach { it.unpack() }
        }
    }

    @Test
    fun sizesAndCountsAreBounded() {
        val big = SongSidecar("sheet-score", "big", "3", 0L, ByteArray(SongSidecars.MAX_PACKED_BYTES - 10))
        val kept = SongSidecars.bounded(listOf(sidecar("a"), big, sidecar("b")))
        assertEquals(listOf("sheet-score/a/3", "sheet-score/b/3"), kept.map { it.id })
        val many = (1..SongSidecars.MAX_ENTRIES + 5).map { sidecar("n$it") }
        assertEquals(SongSidecars.MAX_ENTRIES, SongSidecars.bounded(many).size)
        assertEquals(SongSidecars.MAX_ENTRIES, SongSidecars.split(SongSidecars.attach(PLAIN, many)).sidecars.size)
        // Names that could be anything else are refused
        assertTrue(SongSidecars.bounded(listOf(sidecar("../x"), sidecar("a b"), sidecar(""))).isEmpty())
        // A bomb unpacks to nothing
        val bomb = SongSidecars.gzip(ByteArray(SongSidecars.MAX_UNPACKED_BYTES + 1))
        assertNull(SongSidecar("k", "n", "", 0L, bomb).unpack())
    }

    @Test
    fun theDigestNamesTheSetOnEveryDevice() {
        assertNull(SongSidecars.digest(emptyList()))
        val one = SongSidecars.digest(listOf("a/1/3", "b/2/3"))
        assertEquals(one, SongSidecars.digest(listOf("b/2/3", "a/1/3", "a/1/3")))
        assertFalse(one == SongSidecars.digest(listOf("a/1/3")))
        assertTrue(one!!.length <= 64)
    }

    @Test
    fun nothingIsTransferredWhileNeitherSideChanged() {
        // In step
        assertFalse(SongSidecars.needsTransfer("d", "d", null))
        assertFalse(SongSidecars.needsTransfer(null, null, null))
        // Never brought together: one download
        assertTrue(SongSidecars.needsTransfer("d", null, null))
        assertTrue(SongSidecars.needsTransfer(null, "l", null))
        // Differing for good (a newer version's sidecars in Drive, or some dropped from this device's cache): once
        assertFalse(SongSidecars.needsTransfer("d", "l", SidecarState("d", "l")))
        // Either side changed since
        assertTrue(SongSidecars.needsTransfer("d2", "l", SidecarState("d", "l")))
        assertTrue(SongSidecars.needsTransfer("d", "l2", SidecarState("d", "l")))
        // Taken on opening, this device's still to upload: the next sync does
        assertTrue(SongSidecars.needsTransfer("d", "l", SidecarState("d", SongSidecars.PENDING_UPLOAD)))
        assertFalse(SongSidecars.hasUntaken("d", SidecarState("d", SongSidecars.PENDING_UPLOAD)))
        assertTrue(SongSidecars.hasUntaken("d2", SidecarState("d", "l")))
        assertFalse(SongSidecars.hasUntaken(null, null))
    }

    @Test
    fun anUploadHappensOnlyForWhatDriveLacks() {
        assertFalse(SongSidecars.needsUpload(listOf("a"), listOf("a", "b")))
        assertFalse(SongSidecars.needsUpload(emptyList(), listOf("a")))
        assertTrue(SongSidecars.needsUpload(listOf("a", "c"), listOf("a", "b")))
    }

    @Test
    fun anUploadKeepsWhatOthersCanUseAndDropsTheStale() {
        val local = listOf(sidecar("a"), sidecar("c"))
        val newer = sidecar("n", version = "9")
        val stale = sidecar("old", version = "2")
        val chords = sidecar("x", kind = "chords")
        val union = SongSidecars.union(local, listOf(sidecar("a"), newer, stale, chords)) { it.id == stale.id }
        assertEquals(listOf("sheet-score/a/3", "sheet-score/c/3", "sheet-score/n/9", "chords/x/3"), union.map { it.id })
    }

    @Test
    fun somethingTheUserWroteIsNeverReplacedByWhatIsMade() {
        // Section names a user wrote: a kind of its own, so sheet music made again (same name) can't replace them
        val written = SongSidecar.of("sections", "song", "", 50L, "Verse".toByteArray())
        val made = SongSidecar.of("sheet-score", "song", "3", 90L, "{}".toByteArray())
        val union = SongSidecars.union(listOf(made), listOf(written)) { false }
        assertEquals(setOf("sections/song/", "sheet-score/song/3"), union.map { it.id }.toSet())
        // Two edits of it: this device's (which already took the newer of the two) wins
        val mine = SongSidecar.of("sections", "song", "", 80L, "Chorus".toByteArray())
        assertEquals(listOf("Chorus"), SongSidecars.union(listOf(mine), listOf(written)) { false }.map { String(it.unpack()!!) })
    }

    @Test
    fun theStateSurvivesARestartAndDamage() {
        val dir = Files.createTempDirectory("sidecar-state").toFile()
        try {
            val file = File(dir, "state.json")
            SidecarStateStore(file).apply {
                put("f1", SidecarState("d", "l"))
                put("f2", SidecarState(null, "l2"))
            }
            val again = SidecarStateStore(file)
            assertEquals(SidecarState("d", "l"), again.get("f1"))
            assertEquals(SidecarState(null, "l2"), again.get("f2"))
            again.retainOnly(setOf("f2"))
            assertNull(SidecarStateStore(file).get("f1"))
            assertNotNull(SidecarStateStore(file).get("f2"))
            file.writeText("{\"f1\": [\"d\"")
            // Damaged: forgotten, which costs a download per song, never a wrong answer
            assertNull(SidecarStateStore(file).get("f2"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun whatAnOlderVersionPassedOverIsTakenAfterAnUpdate() {
        val dir = Files.createTempDirectory("sidecar-state").toFile()
        try {
            val file = File(dir, "state.json")
            SidecarStateStore(file).apply {
                // Drive held a kind the older version didn't know
                put("f1", SidecarState("d", "l"))
                put("f2", SidecarState("same", "same"))
            }
            val updated = SidecarStateStore(file, "sections,lyrics")
            assertNull(updated.get("f1"))
            assertEquals(SidecarState("same", "same"), updated.get("f2"))
            updated.put("f1", SidecarState("d", "l2"))
            updated.retainOnly(setOf("f1", "f2"))
            // Once: the same version keeps what it found
            assertEquals(SidecarState("d", "l2"), SidecarStateStore(file, "sections,lyrics").get("f1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    companion object {
        /** A one-track MIDI file holding one note of [pitch]. */
        fun midi(pitch: Int): ByteArray {
            val track = byteArrayOf(0, 0x90.toByte(), (60 + pitch).toByte(), 64, 0x60, 0x80.toByte(), (60 + pitch).toByte(), 0, 0, 0xFF.toByte(), 0x2F, 0)
            return ByteBuffer.allocate(14 + 8 + track.size)
                .putInt(0x4D546864).putInt(6).putShort(0).putShort(1).putShort(96)
                .putInt(0x4D54726B).putInt(track.size).put(track)
                .array()
        }

        val PLAIN = midi(0)
    }

    @Test
    fun aFullFileLeavesOutTheMusicXmlFirst() {
        val big = ByteArray(SongSidecars.MAX_PACKED_BYTES / 2) { (it * 31 % 251).toByte() }
        val xml = sidecar("level", java.util.Random(1).let { r -> ByteArray(big.size).also(r::nextBytes) }, kind = "sheet-musicxml")
        val answer = sidecar("level.2.3", java.util.Random(2).let { r -> ByteArray(big.size).also(r::nextBytes) }, kind = "sheet-answer")
        val kept = SongSidecars.bounded(listOf(xml, answer)).map { it.kind }
        assertEquals(listOf("sheet-answer"), kept)
    }
}
