package com.lumenchord.pianoweave.midi

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The hands found in textures whose hands every pianist knows, and what a file says of them itself. */
class HandSplitterTest {

    /** "C4 E4+G4:2 -": keys struck together, how many [unit]s they last (1 unless said), and rests. */
    private fun line(text: String, unit: Double, isLeft: Boolean): List<MidiNoteEvent> {
        var at = 0.0
        return text.split(' ').flatMap { word ->
            val keys = word.substringBefore(':')
            val length = word.substringAfter(':', "1").toDouble()
            val start = at
            at += length
            if (keys == "-") emptyList() else keys.split('+').map {
                MidiNoteEvent(pitch(it), (start * unit).toLong(), (length * unit * 0.95).toLong(), 80, isLeftHand = isLeft)
            }
        }
    }

    private fun pitch(name: String): Int {
        val step = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11).getValue(name[0])
        return step + (if ('#' in name) 1 else if ('b' in name) -1 else 0) + 12 * (name.last().digitToInt() + 1)
    }

    private fun piece(right: String, left: String, unit: Double) =
        (line(right, unit, false) + line(left, unit, true)).sortedWith(compareBy({ it.startMs }, { it.pitch }))

    /** The share of [notes] whose hand is found. */
    private fun found(notes: List<MidiNoteEvent>): Double {
        val split = HandSplitter.split(notes.map { it.copy(isLeftHand = null) })
        return notes.indices.count { split[it] == notes[it].isLeftHand }.toDouble() / notes.size
    }

    private fun assertFound(least: Double, notes: List<MidiNoteEvent>) = found(notes).let { assertTrue("only $it found", it >= least) }

    @Test
    fun triplets_overHeldOctaves_areTheRightHands_thoughTheyGoBelowMiddleC() = assertFound(
        1.0, piece(List(8) { "G#3 C#4 E4" }.joinToString(" ") + " A3 C#4 E4 A3 C#4 E4 A3 D4 F#4 A3 D4 F#4", "C#2+C#3:12 B1+B2:12 A1+A2:6 F#1+F#2:6", 350.0)
    )

    @Test
    fun aWaltzingBassAndItsChords_areTheLeftHands() = assertFound(
        1.0, piece("E5 G5 C6 G5 E5 D5 C5 E5 D5 F5 A5 F5 D5 B4 G4 B4",
            "C2 E3+G3+C4 G2 E3+G3+C4 C2 E3+G3+C4 G2 E3+G3+C4 G2 F3+G3+B3 D2 F3+G3+B3 G2 F3+G3+B3 D2 F3+G3+B3", 300.0)
    )

    @Test
    fun wideBrokenChords_goAboveMiddleC_inTheLeftHand() = assertFound(
        0.97, piece("C5:4 E5:4 D5:4 G5:4 A4:4 C5:4 B4:8", "C2 G2 C3 E3 G3 E3 C3 G2 G2 D3 G3 B3 D4 B3 G3 D3 F2 C3 F3 A3 C4 A3 F3 C3 G2 D3 G3 B3", 180.0)
    )

    @Test
    fun aScaleBelongsToOneHand_acrossMiddleC() {
        assertFound(1.0, piece("C4 D4 E4 F4 G4 A4 B4 C5 D5 E5 F5 G5 A5 B5 C6 B5 A5 G5 F5 E5 D5 C5 B4 A4 G4 F4 E4 D4 C4:4", "C3+E3+G3:8 F3+A3:8 G2+D3+F3:8 C3+E3+G3:8", 130.0))
        assertFound(1.0, piece("E5+G5+C6:8 F5+A5+C6:8 E5+G5+C6:8", "C2 D2 E2 F2 G2 A2 B2 C3 D3 E3 F3 G3 A3 B3 C4 D4 C4 B3 A3 G3 F3 E3 D3 C3", 130.0))
    }

    @Test
    fun bothHandsLow_andATuneTheyShare() {
        assertFound(1.0, piece("E3 G3 C4 G3 F3 A3 C4 A3 G3:4", "C2:4 F2:4 C2+G2:4", 250.0))
        // An accompaniment wholly above middle C, and a tune passed close over the left hand
        assertFound(0.85, piece("C5:4 E5:2 G5:2 B4:3 C5:.5 D5:.5 C5:2 -:2", "C4 G4 E4 G4 C4 G4 E4 G4 D4 G4 F4 G4 C4 G4 E4 G4", 220.0))
        assertFound(0.9, piece("E5 D#5 E5 D#5 E5 B4 D5 C5 A4:2 - C4 E4 A4 B4:2 - E4 G#4 B4 C5:2", "-:8 A2 E3 A3 -:3 E2 E3 G#3 -:3 A2 E3 A3", 140.0))
    }

    private fun song(notes: List<MidiNoteEvent>, vararg tracks: HandSplitter.Track) =
        MidiSong(notes.map { it.copy(isLeftHand = null) }, emptyList(), tracks = tracks.toList())

    /** Each hand's notes in the other's register, so that only the file can say whose they are. */
    private val crossed = listOf(MidiNoteEvent(80, 0, 400, 80, track = 1), MidiNoteEvent(40, 0, 400, 80, track = 2))

    @Test
    fun aFileThatNamesItsHands_isBelieved_unlessItIsTheFullLevel() {
        val tempo = HandSplitter.Track("", null)
        val file = song(crossed, tempo, HandSplitter.Track("Piano left hand", 0), HandSplitter.Track("Piano right hand", 0))
        assertEquals(listOf(true, false), HandSplitter.withHands(file).map { it.isLeftHand })
        assertEquals(listOf(false, true), HandSplitter.withHands(file, fileKnows = false).map { it.isLeftHand })
        assertEquals(listOf(true, false), HandSplitter.withHands(song(crossed, tempo, HandSplitter.Track("Piano LH", 0), HandSplitter.Track("Piano RH", 0))).map { it.isLeftHand })
        // Two staves with no names: the lower one is the left hand's
        assertEquals(listOf(false, true), HandSplitter.withHands(song(crossed, tempo, HandSplitter.Track("Piano", 0), HandSplitter.Track("Piano", 0))).map { it.isLeftHand })
    }

    @Test
    fun severalInstruments_drums_orOneVoice_haveNoHands() {
        val none = HandSplitter.Track("", null)
        assertFalse(HandSplitter.withHands(song(crossed, none, HandSplitter.Track("voice", 52), HandSplitter.Track("piano", 0))).haveHands())
        assertFalse(HandSplitter.withHands(song(crossed.map { it.copy(channel = DRUM_CHANNEL) }, none, none, none)).haveHands())
        assertFalse(HandSplitter.withHands(song(line("C5 D5 E5 F5 G5 A5 G5 F5 E5", 250.0, false), none)).haveHands())
        assertFalse(HandSplitter.withHands(song(emptyList())).haveHands())
    }

    @Test
    fun aChoiceShowsItsHandOnly_andAllNotesWhereThereAreNoHands() {
        val left = MidiNoteEvent(40, 0, 400, 80, isLeftHand = true)
        val right = left.copy(isLeftHand = false)
        val unknown = left.copy(isLeftHand = null)
        assertEquals(listOf(left, unknown), listOf(left, right, unknown).filter(HandChoice.LEFT::shows))
        assertEquals(listOf(right, unknown), listOf(left, right, unknown).filter(HandChoice.RIGHT::shows))
        assertEquals(3, listOf(left, right, unknown).count(HandChoice.BOTH::shows))
    }

    @Test
    fun hoursOfDenseMusic_andNotesThatNeverEnd_areReadQuickly_andTheSameEveryTime() {
        val random = Random(3)
        val long = List(60_000) { MidiNoteEvent(random.nextInt(21, 109), it / 4 * 150L, if (it % 50 == 0) 40_000_000L else 300L, 80) }
        HandSplitter.split(long.take(2_000))
        val start = System.nanoTime()
        val split = HandSplitter.split(long)
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue("took $seconds s", seconds < 15)
        assertArrayEquals(split.copyOf(500), HandSplitter.split(long).copyOf(500))
    }
}
