package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Sheet music in the key it is played in: spelled as the server spells (app/sheet_music.py `_Speller`, `_key`), so
 * the sheet drawn on the device and the MusicXML the server makes of a moved MIDI file agree.
 */
class SheetTransposeTest {
    private val score = (SheetScoreParser.parse(SheetScoreParserTest.FIXTURE) as SheetParse.Ok).score

    @Test
    fun theKeyMovesWithTheTonicAsTheServerNamesIt() {
        assertEquals(2, SheetTranspose.fifths(0, 2))     // C to D
        assertEquals(5, SheetTranspose.fifths(0, -1))    // C to B
        assertEquals(-5, SheetTranspose.fifths(0, 1))    // C to D flat, not C sharp
        assertEquals(6, SheetTranspose.fifths(0, 6))     // C to F sharp
        assertEquals(-3, SheetTranspose.fifths(-1, -2))  // F to E flat
        assertEquals(7, SheetTranspose.fifths(7, 12))    // an octave keeps even seven sharps
        assertEquals(6, SheetTranspose.fifths(-3, 3))    // E flat to F sharp
    }

    @Test
    fun notesAreSpelledInTheNewKey() {
        val up = score.transposed(2)
        assertEquals(2, up.fifths)
        val notes = up.events.flatMap { it.notes }
        // C E (in C) become D F sharp (in D): no accidentals, the key has them
        val d = notes.first { it.pitch == 62 }
        assertEquals(Triple('D', 0, null), Triple(d.step, d.alter, d.accidental))
        val fSharp = notes.first { it.pitch == 66 }
        assertEquals(Triple('F', 1, null), Triple(fSharp.step, fSharp.alter, fSharp.accidental))
        // F sharp (an accidental in C) becomes G sharp, an accidental in D
        val gSharp = notes.first { it.pitch == 68 }
        assertEquals(Triple('G', 1, 1), Triple(gSharp.step, gSharp.alter, gSharp.accidental))
        // The bars, times and onsets stay
        assertEquals(score.measures, up.measures)
        assertEquals(score.events.map { it.timeMs }, up.events.map { it.timeMs })
        assertEquals(score.events.flatMap { it.notes }.map { it.onsetMs }, notes.map { it.onsetMs })
        assertEquals(score.events.flatMap { it.notes }.map { it.pitch + 2 }, notes.map { it.pitch })
    }

    @Test
    fun aFlatKeyIsSpelledInFlats() {
        val up = score.transposed(1)
        assertEquals(-5, up.fifths)
        val dFlat = up.events.flatMap { it.notes }.first { it.pitch == 61 }
        assertEquals(Triple('D', -1, null), Triple(dFlat.step, dFlat.alter, dFlat.accidental))
        // F sharp up a semitone is G, natural in D flat: written with its natural sign
        val g = up.events.flatMap { it.notes }.first { it.pitch == 67 && it.onsetMs == 500L }
        assertEquals(Triple('G', 0, 0), Triple(g.step, g.alter, g.accidental))
    }

    @Test
    fun aTiedNoteNeverRepeatsItsAccidental() {
        // C5 tied over the bar, down to B in B major: the second half of a tie is written plain, whatever the key
        val down = score.transposed(-1)
        val tied = down.events.filter { it.tieStop }.flatMap { it.notes }
        assertEquals(listOf<Int?>(null), tied.map { it.accidental })
    }

    @Test
    fun noTranspositionIsTheSameScore() {
        assertSame(score, score.transposed(0))
    }

    @Test
    fun pitchesStayOnTheKeyboard() {
        assertEquals(127, SheetTranspose.pitch(127, 0))
        assertEquals(117, SheetTranspose.pitch(125, 4))
        assertEquals(10, SheetTranspose.pitch(2, -4))
    }

    @Test
    fun aMidiFileMovesItsNotesAndKeyButNotItsDrums() {
        val moved = MidiTranspose.transpose(MIDI, 2)!!
        val expected = MIDI.copyOf().also {
            it[NOTE_AT] = 62
            it[RUNNING_AT] = 66
            it[NOTE_OFF_AT] = 62
            it[KEY_AT] = 2
        }
        assertArrayEquals(expected, moved)
        assertEquals(36, moved[DRUM_AT].toInt())
        assertSame(MIDI, MidiTranspose.transpose(MIDI, 0))
    }

    @Test
    fun aDamagedMidiFileIsRefusedWithoutAnException() {
        for (length in 0 until MIDI.size - 1) {
            // Any length is either walked or refused; never thrown
            MidiTranspose.transpose(MIDI.copyOf(length), 3)
        }
        assertNull(MidiTranspose.transpose("not a midi file at all".toByteArray(), 3))
        // A track claiming more than the file holds
        val long = MIDI.copyOf().also { it[21] = 0x7F }
        assertNull(MidiTranspose.transpose(long, 3))
    }

    private companion object {
        private val TRACK = byteArrayOf(
            0x00, 0xFF.toByte(), 0x59, 0x02, 0x00, 0x00,          // key signature: C major
            0x00, 0x90.toByte(), 60, 100,                          // note on, channel 1
            0x10, 64, 100,                                         // running status
            0x00, 0x99.toByte(), 36, 100,                          // a drum, channel 10
            0x00, 0xC0.toByte(), 5,                                // program change: one data byte
            0x00, 0xF0.toByte(), 0x02, 0x01, 0xF7.toByte(),        // system exclusive
            0x20, 0x80.toByte(), 60, 0,                            // note off
            0x00, 0xFF.toByte(), 0x2F, 0x00                        // end of track
        )
        val MIDI = byteArrayOf(0x4D, 0x54, 0x68, 0x64, 0, 0, 0, 6, 0, 0, 0, 1, 0x01, 0xE0.toByte()) +
                byteArrayOf(0x4D, 0x54, 0x72, 0x6B, 0, 0, 0, TRACK.size.toByte()) + TRACK
        const val KEY_AT = 22 + 4
        const val NOTE_AT = 22 + 8
        const val RUNNING_AT = 22 + 11
        const val DRUM_AT = 22 + 15
        const val NOTE_OFF_AT = 22 + 27
    }
}
