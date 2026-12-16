package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Words on sheet music: on the tune's notes where it is there, else on the beats; laid out clear of each other and of the notes. */
class SheetLyricsTest {
    private val c5 = note(72, 'C', 5)

    private fun note(pitch: Int, step: Char, octave: Int) = SheetNote(pitch, step, 0, octave, null, 0)

    /** A treble or bass note at grid step [start] (four a beat, half a second a beat). */
    private fun event(start: Int, steps: Int, note: SheetNote? = c5, staff: Int = 1, tieStop: Boolean = false) = SheetEvent(
        staff, start / 16, start, steps, when { steps >= 16 -> NoteValue.WHOLE; steps >= 8 -> NoteValue.HALF; steps >= 4 -> NoteValue.QUARTER; steps >= 2 -> NoteValue.EIGHTH; else -> NoteValue.SIXTEENTH },
        0, start * 125L, listOfNotNull(note), false, tieStop, false)

    private fun score(bars: Int, events: List<SheetEvent>, fifths: Int = 0) = SheetScore("t", fifths, false, 4,
        (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) },
        events.sortedWith(compareBy({ it.measure }, { it.staff }, { it.start })), bars * 2_000L)

    private fun SheetLyrics.said() = words.map { it.text to it.position }

    @Test
    fun aTuneOfOneNoteASyllableTakesItsWords() {
        // Quarters; "morning" has two
        val s = score(2, (0 until 8).map { event(it * 4, 4) })
        val set = SheetLyrics.of(s, listOf(LyricLine(0, "See the morning light on the hill", 4_000)))
        assertEquals(listOf("See" to 0, "the" to 4, "morning" to 8, "light" to 16, "on" to 20, "the" to 24, "hill" to 28), set.said())
        assertTrue(set.isMatched)
    }

    @Test
    fun heldNotesAndAPickupKeepTheWordsOnTheirNotes() {
        // A pickup on the last beat, then a held note, then two quarters; a held note's tie is no new word's
        val s = score(3, listOf(event(12, 4), event(16, 8), event(24, 4), event(28, 4), event(32, 8), event(40, 8, tieStop = true)))
        val set = SheetLyrics.of(s, listOf(LyricLine(1_500, "Oh sing with me now", 4_600)))
        assertEquals(listOf("Oh" to 12, "sing" to 16, "with" to 24, "me" to 28, "now" to 32), set.said())
        assertTrue(set.isMatched)
    }

    @Test
    fun withoutATuneTheWordsStandOnBeats() {
        // Only a bass: nothing claimed
        val s = score(2, (0 until 4).map { event(it * 8, 8, note(36, 'C', 2), staff = 2) })
        val set = SheetLyrics.of(s, listOf(LyricLine(0, "one two three four", 2_250)))
        assertEquals(listOf("one" to 0, "two" to 4, "three" to 8, "four" to 12), set.said())
        assertFalse(set.isMatched)
        // A fast figure in the treble is no tune either
        val busy = score(1, (0 until 16).map { event(it, 1) })
        assertFalse(SheetLyrics.of(busy, listOf(LyricLine(0, "one two three", 2_000))).isMatched)
        assertNull(SheetLyrics.onNotes(busy, SheetLyrics.melody(busy), longArrayOf(0, 600, 1_200, 2_000), listOf(1, 1, 1)))
    }

    @Test
    fun moreWordsThanPlacesShareThem() {
        val s = score(1, listOf(event(0, 16)))
        val set = SheetLyrics.of(s, listOf(LyricLine(0, "a b c d e f g h i j k l", 1_000)))
        assertTrue(set.words.size <= 5)
        assertEquals("a b c d e f g h i j k l", set.words.joinToString(" ") { it.text })
        assertTrue(set.words.zipWithNext().all { (a, b) -> a.position < b.position })
        assertFalse(set.isMatched)
    }

    @Test
    fun nearlyEveryLineMustMatch() {
        val tune = (0 until 32).map { event(it * 4, 4) }
        val s = score(10, tune)
        val lines = (0 until 4).map { LyricLine(it * 4_000L, "See the morning light on the hill", it * 4_000L + 4_000) }
        assertTrue(SheetLyrics.of(s, lines).isMatched)
        // One of five over a rest
        assertFalse(SheetLyrics.of(s, lines + LyricLine(17_000, "and nothing here is played", 19_000)).isMatched)
        assertFalse(SheetLyrics.of(s, emptyList()).isMatched)
    }

    @Test
    fun transposingKeepsThePlaces() {
        val s = score(2, (0 until 8).map { event(it * 4, 4) })
        val lines = listOf(LyricLine(0, "See the morning light on the hill", 4_000))
        assertEquals(SheetLyrics.of(s, lines).said(), SheetLyrics.of(s.transposed(5), lines).said())
    }

    private fun laidOut(s: SheetScore, lines: List<LyricLine>, width: Float, letter: Float = 9f): SheetLayout {
        val set = SheetLyrics.of(s, lines)
        return SheetLayout(s, width, 10f, lyrics = MeasuredLyrics(set, FloatArray(set.words.size) { set.words[it].text.length * letter }))
    }

    /** Every word once, in its system, inside it, over no other word, and under every note. */
    private fun check(layout: SheetLayout) {
        val set = layout.lyrics!!
        assertEquals(set.lyrics.words.indices.toList(), layout.systems.flatMap { it.words }.map { it.index }.sorted())
        for (system in layout.systems) {
            for (word in system.words) assertTrue(layout.score.measureAt(set.lyrics.words[word.index].position.toFloat()) in system.firstMeasure..system.lastMeasure)
            for (row in system.words.groupBy { it.row }.values) for ((a, b) in row.zipWithNext()) assertTrue(a.x + set.widths[a.index] * system.wordsScale < b.x)
            for (word in system.words) assertTrue(word.x + set.widths[word.index] * system.wordsScale <= layout.width - layout.marginX + 1f)
            val low = verticalReach(layout, system, system.firstMeasure..system.lastMeasure).second
            if (system.words.isNotEmpty()) assertTrue(system.top + system.wordsTop > low)
            // And the next system's notes under the words
            val next = layout.systems.getOrNull(system.index + 1) ?: continue
            val bottom = system.top + system.wordsTop + (system.words.maxOfOrNull { it.row + 1 } ?: 0) * 10f * MeasuredLyrics.LINE
            if (system.words.isNotEmpty()) assertTrue(verticalReach(layout, next, next.firstMeasure..next.lastMeasure).first >= bottom)
        }
    }

    @Test
    fun aLineGoesOnUnderTheNextSystem() {
        val s = score(8, (0 until 32).map { event(it * 4, 4) })
        val layout = laidOut(s, listOf(LyricLine(0, "See the morning light on the hill and the river below the road so far away from home", 16_000)), 420f)
        assertTrue(layout.systems.count { it.words.isNotEmpty() } > 1)
        check(layout)
    }

    @Test
    fun longWordsMakeRoomAndStayOnTheirNotes() {
        val s = score(4, (0 until 64).map { event(it, 1) })
        val layout = laidOut(s, listOf(LyricLine(0, "Extraordinarily straightforward throughout unbelievable congratulations notwithstanding", 8_000)), 700f, letter = 14f)
        check(layout)
        for (system in layout.systems) for (word in system.words) {
            val at = layout.lyrics!!.lyrics.words[word.index].position
            assertEquals(layout.xOf(s.measureAt(at.toFloat()), at.toFloat()), word.x, 0.5f)
        }
        // Too much for even a bar of its own: smaller, then on more lines
        check(laidOut(s, listOf(LyricLine(0, "Extraordinarily straightforward throughout unbelievable congratulations", 2_000)), 300f, letter = 14f))
    }

    @Test
    fun wordsStandUnderNotesFarBelowTheStaffAndOverHighOnes() {
        val low = (0 until 16).map { event(it * 2, 2, note(21, 'A', 0), staff = 2) }
        val high = (32 until 64 step 4).map { event(it, 4, note(108, 'C', 8)) }
        val s = score(4, low + high)
        val layout = laidOut(s, listOf(LyricLine(0, "down in the valley the low notes are", 4_000), LyricLine(4_000, "up on the hill", 7_000)), 360f)
        check(layout)
    }

    @Test
    fun withoutWordsNothingChanges() {
        val s = score(6, (0 until 24).map { event(it * 4, 4) })
        val plain = SheetLayout(s, 500f, 10f)
        val empty = SheetLayout(s, 500f, 10f, lyrics = null)
        assertEquals(plain.systems.map { it.top to it.height }, empty.systems.map { it.top to it.height })
        assertEquals(10f * (5 + 4 + 6 + 4 + 5), plain.systems[0].height, 0f)
        assertEquals(plain.height, plain.systems.last().let { it.top + it.height + plain.systemGap }, 0.01f)
    }
}
