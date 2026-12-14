package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.cloud.SongSidecarsTest
import com.lumenchord.pianoweave.midi.MidiVariants
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Sheet music between two devices through the song's Drive file: what one device keeps, the other takes with the song
 * and draws without asking the server, and only after the checks a server's answer gets. Sheet music for other notes
 * (a song replaced by a newer copy), for an older engraving, or damaged is never kept.
 */
class SheetSidecarsTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("sheet-sidecars").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun device(name: String) = SheetSidecars(SheetMusicStore(File(dir, name)))

    private val easy = SongSidecarsTest.midi(2)
    private val full = SongSidecarsTest.PLAIN
    private val song = MidiVariants.bundle(mapOf(MidiVariants.FULL to full, MidiVariants.EASY to easy))
    private val content get() = SongContent(null, song)
    private val score = SheetScoreParserTest.FIXTURE.toByteArray()
    private val xml = """<?xml version="1.0" encoding="UTF-8"?>
<score-partwise version="4.0"><part id="P1"/></score-partwise>
""".toByteArray()

    private fun store(name: String) = SheetMusicStore(File(dir, name))

    @Test
    fun everyLevelsSheetMusicGoesFromOneDeviceToAnother() {
        val a = store("a")
        a.write(SheetMusicStore.keyFor(full), SheetMusicStore.Kind.SCORE, score)
        a.write(SheetMusicStore.keyFor(easy), SheetMusicStore.Kind.SCORE, score)
        a.write(SheetMusicStore.keyFor(full), SheetMusicStore.Kind.MUSICXML, xml)
        val sent = device("a").read(content)
        assertEquals(3, sent.size)
        assertEquals(sent.map { it.id }.toSet(), device("a").ids(content).toSet())

        // Through the Drive file, as the sync uploads and downloads it
        val drive = SongSidecars.split(SongSidecars.attach(song, sent))
        assertArrayEquals(song, drive.midi)
        val b = device("b")
        val taken = drive.sidecars.map { b.take(SongContent(null, drive.midi), it) }
        assertEquals(List(3) { SongSidecars.Taken.STORED }, taken)
        assertArrayEquals(score, store("b").read(SheetMusicStore.keyFor(easy), SheetMusicStore.Kind.SCORE))
        assertArrayEquals(xml, store("b").read(SheetMusicStore.keyFor(full), SheetMusicStore.Kind.MUSICXML))
        // Both devices name the same set: the next sync transfers nothing
        assertEquals(SongSidecars.digest(device("a").ids(content)), SongSidecars.digest(b.ids(content)))
        // Taken again: already here
        assertEquals(SongSidecars.Taken.HELD, b.take(content, drive.sidecars[0]))
    }

    @Test
    fun sheetMusicIsCheckedAsTheServersAnswerIs() {
        val b = device("b")
        val key = SheetMusicStore.keyFor(full)
        fun of(kind: String, data: ByteArray) = SongSidecar.of(kind, key, "${SheetMusicStore.ENGRAVING}", 0L, data)
        assertEquals(SongSidecars.Taken.STALE, b.take(content, of("sheet-score", score.copyOf(score.size - 5))))
        assertEquals(SongSidecars.Taken.STALE, b.take(content, of("sheet-score", "{}".toByteArray())))
        assertEquals(SongSidecars.Taken.STALE, b.take(content, of("sheet-musicxml", xml.copyOf(xml.size - 20))))
        assertEquals(SongSidecars.Taken.STALE, b.take(content, SongSidecar("sheet-score", key, "${SheetMusicStore.ENGRAVING}", 0L, byteArrayOf(1, 2))))
        assertNull(store("b").read(key, SheetMusicStore.Kind.SCORE))
        assertTrue(b.ids(content).isEmpty())
    }

    @Test
    fun sheetMusicOfOtherNotesOrAnotherEngravingIsNotKept() {
        val b = device("b")
        // A replaced song: the old notes' sheet music names a level this song doesn't have
        val other = SheetMusicStore.keyFor(SongSidecarsTest.midi(7))
        assertEquals(SongSidecars.Taken.STALE, b.take(content, SongSidecar.of("sheet-score", other, "${SheetMusicStore.ENGRAVING}", 0L, score)))
        val key = SheetMusicStore.keyFor(full)
        assertEquals(SongSidecars.Taken.STALE, b.take(content, SongSidecar.of("sheet-score", key, "${SheetMusicStore.ENGRAVING - 1}", 0L, score)))
        // A newer app's: left in Drive for it
        assertEquals(SongSidecars.Taken.FOREIGN, b.take(content, SongSidecar.of("sheet-score", key, "${SheetMusicStore.ENGRAVING + 1}", 0L, score)))
        assertTrue(b.ids(content).isEmpty())
    }

    @Test
    fun aPlainSongKeptWholeByAnOlderVersionHasTheSameKeys() {
        // An older version downloaded the Drive file, sidecars and all, into the song's local file
        val plain = SongSidecarsTest.PLAIN
        val keptWhole = SongSidecars.attach(plain, listOf(SongSidecar.of("sheet-score", "k", "3", 0L, score)))
        assertEquals(device("a").levelKeys(SongContent(null, plain)), device("a").levelKeys(SongContent(null, keptWhole)))
        assertEquals(listOf(SheetMusicStore.keyFor(plain)), device("a").levelKeys(SongContent(null, plain)))
    }
}
