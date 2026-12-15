package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The chord chart: read from the server's answer (whole, partial, or damaged: never a crash, never a bad index),
 * and laid out as a chord sheet writes it: a cell per beat, a dot where nothing changes, simple or full chords,
 * moved to another key, and chords by time for a song without bars to trust.
 */
class ChordChartTest {

    private fun chart(json: String = CHART, measures: Int = 4) = ChordChartParser.parse(json, measures)!!

    /** A score of [lengths] bars (grid steps, 4 to a quarter), [msPerStep] apart, with no notes: the chart needs only bars. */
    private fun score(vararg lengths: Int, time: Pair<Int, Int> = 4 to 4, msPerStep: Long = 125): SheetScore {
        var start = 0
        val measures = lengths.mapIndexed { i, length ->
            SheetMeasure(i + 1, start, length, start * msPerStep, if (i == 0) time else null).also { start += length }
        }
        return SheetScore("t", 0, false, 4, measures, emptyList(), start * msPerStep)
    }

    @Test
    fun aWholeChartIsRead() {
        val c = chart()
        assertTrue(c.metered)
        assertEquals(ChartKey("D", 2, false, 2), c.key)
        assertEquals(ChartKey("B", 11, true, 2), c.relative)
        assertEquals(ChartTempo(96, 88, 104, false), c.tempo)
        assertEquals(4 to 4, c.meter)
        assertEquals(3, c.chords.size)
        assertEquals("F#", c.chords[2].bass)
        assertEquals(listOf(null, 0, 1, 2, 0), c.changes.map { it.chord })
        assertEquals(2_000L, c.changes[2].ms)
        assertEquals(listOf("intro", "verse"), c.sections.map { it.name })
        assertEquals(0, c.sections[1].repeatOf)
        assertEquals(ChartKey("E", 4, false, 4), c.sections[1].key)
    }

    @Test
    fun anAbsentChartIsNone() {
        assertNull(ChordChartParser.extract(SheetScoreParserTest.FIXTURE))
        assertNotNull(ChordChartParser.extract(SheetScoreParserTest.FIXTURE.replaceFirst("{", "{\"chart\":$CHART,")))
        assertNull(ChordChartParser.extract("not json"))
        assertNull(ChordChartParser.extract("{\"chart\": [1, 2]}"))
    }

    @Test
    fun aPartialChartKeepsWhatIsThere() {
        // No tempo, meter, sections or relative key: still a chart
        val bare = chart("""{"metered": true, "key": {"tonic": "C", "pc": 0, "mode": "major", "fifths": 0},
            "chords": [{"root": "C", "root_pc": 0, "quality": "", "simple": ""}],
            "changes": [{"measure": 0, "start": 0, "seconds": 0, "chord": 0}]}""")
        assertNull(bare.tempo)
        assertNull(bare.meter)
        assertNull(bare.relative)
        assertTrue(bare.sections.isEmpty())
        // No "metered": chords by time, never bars that may not follow the music
        assertFalse(chart(CHART.replace("\"metered\": true", "\"x\": 1")).metered)
        // Not metered: tempo and sections are not used even if sent
        val unmetered = chart(CHART.replace("\"metered\": true", "\"metered\": false"))
        assertNull(unmetered.tempo)
        assertTrue(unmetered.sections.isEmpty())
    }

    @Test
    fun damagedPartsAreLeftOut() {
        // A change naming no chord, a section past the bars, an overlapping one, a repeat of another group
        val damaged = CHART
            .replace("\"chord\": 2", "\"chord\": 9")
            .replace("\"start\": 2, \"end\": 4", "\"start\": 2, \"end\": 9")
        val c = chart(damaged)
        assertEquals(4, c.changes.size)
        assertEquals(1, c.sections.size)
        val overlapping = chart(CHART.replace("\"start\": 2, \"end\": 4", "\"start\": 1, \"end\": 4"))
        assertEquals(1, overlapping.sections.size)
        val otherGroup = chart(CHART.replace("\"group\": 0, \"start\": 2", "\"group\": 1, \"start\": 2"))
        assertNull(otherGroup.sections[1].repeatOf)
        // An unknown name is a plain section
        assertEquals("section", chart(CHART.replace("\"verse\"", "\"solo\"")).sections[1].name)
        // A chord with a quality this app doesn't know: no chart rather than a wrong one
        assertNull(ChordChartParser.parse(CHART.replace("\"maj7\"", "\"13b9\""), 4))
        assertNull(ChordChartParser.parse(CHART.replace("\"tonic\": \"D\"", "\"tonic\": \"H\""), 4))
    }

    @Test
    fun garbageNeverThrows() {
        for (text in listOf("", "null", "[]", "{}", "{\"key\": 1}", "{\"key\": {}, \"chords\": {}, \"changes\": []}")) {
            assertNull(text, ChordChartParser.parse(text))
        }
        val random = Random(5)
        val alphabet = "{}[]\",:0123456789-.eE truefalsnul\\"
        repeat(3_000) {
            val text = StringBuilder(CHART)
            repeat(1 + random.nextInt(4)) {
                val at = random.nextInt(text.length)
                text.setCharAt(at, alphabet[random.nextInt(alphabet.length)])
            }
            val parsed = ChordChartParser.parse(text.toString(), 4) ?: return@repeat
            // Whatever survives is safe to lay out
            parsed.changes.forEach { change -> assertTrue(change.chord == null || change.chord in parsed.chords.indices) }
            parsed.sections.forEach { s -> assertTrue(s.start in 0 until s.end && s.end <= 4) }
            ChordChartLayout(score(16, 16, 16, 16), parsed).bars
        }
    }

    @Test
    fun barsHaveACellPerBeatAndADotWhereNothingChanges() {
        val layout = ChordChartLayout(score(16, 16, 16, 16), chart())
        val text = layout.bars.map { layout.barText(it, simple = false, semitones = 0, noChord = "N.C.") }
        assertEquals(
            listOf("| N.C. . D . |", "| Gmaj7 . . D/F# |", "| D/F# . . . |", "| D . . . |"),
            text
        )
    }

    @Test
    fun aBarInThreeHasThreeBeatsAndAPickupItsOwn() {
        val c = chart(CHART.replace("\"meter\": [4, 4]", "\"meter\": [3, 4]"), measures = 4)
        val layout = ChordChartLayout(score(4, 12, 12, 12, time = 3 to 4), c)
        assertEquals(listOf(1, 3, 3, 3), layout.bars.map { it.cells.size })
    }

    @Test
    fun simpleChordsDropTheColourAndTheBass() {
        val layout = ChordChartLayout(score(16, 16, 16, 16), chart())
        assertEquals("| G . . D |", layout.barText(layout.bars[1], simple = true, semitones = 0, noChord = "N.C."))
    }

    @Test
    fun movedChordsAreSpelledInTheNewKey() {
        val c = chart()
        val slash = c.chords[2] // D/F#
        assertEquals("E/G#", ChordSymbols.symbol(slash, false, 2, c.key.fifths))
        // Down a semitone: D major to Db major, five flats
        assertEquals("Db/F", ChordSymbols.symbol(slash, false, -1, c.key.fifths))
        // Simple: no bass; D up a tritone is Ab major's tonic, four flats
        assertEquals("Ab", ChordSymbols.symbol(slash, true, 6, c.key.fifths))
        assertEquals("Cmaj7", ChordSymbols.symbol(c.chords[1], false, 5, c.key.fifths))
        // An octave is no move: the server's spelling stays
        assertEquals("D/F#", ChordSymbols.symbol(slash, false, 12, c.key.fifths))
        assertEquals(ChartKey("Eb", 3, false, -3), ChordSymbols.key(c.key, 1))
        assertEquals(ChartKey("C", 0, true, -3), ChordSymbols.key(c.relative!!, 1))
        // A section in its own key spells its chords in it
        val layout = ChordChartLayout(score(16, 16, 16, 16), c)
        assertEquals(2, layout.fifthsAt(0))
        assertEquals(4, layout.fifthsAt(2))
    }

    @Test
    fun aChordIsSetAsPrintedButReadsTheSame() {
        val parts = ChordSymbols.Parts("F#", "m7", "C#")
        val set = ChordTypeset.annotated(parts, androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp))
        assertEquals("F#m7/C#", set.text)
        // The minor's m on the line, the 7 raised
        assertTrue(set.spanStyles.any { it.item.baselineShift != null && set.text.substring(it.start, it.end) == "7" })
        assertEquals("Dsus4", ChordSymbols.Parts("D", "sus4", null).toString())
    }

    @Test
    fun aChartWithoutBarsGoesByTime() {
        val c = chart(CHART.replace("\"metered\": true", "\"metered\": false"))
        val layout = ChordChartLayout(score(16, 16, 16, 16), c)
        assertTrue(layout.bars.isEmpty())
        assertTrue(layout.blocks.isEmpty())
        // No lines from the server: the chords four to a line, without the change to no chord
        assertEquals(listOf(listOf(1, 2, 3, 4)), layout.lineBlocks.single().lines)
        assertEquals(-1, layout.changeAt(500))
        assertEquals(1, layout.changeAt(1_000))
        assertEquals(2, layout.changeAt(2_100))
        assertEquals(4, layout.changeAt(99_000))
        assertEquals("1:05", ChordChartLayout.clock(65_400))
        assertEquals("1:00:00", ChordChartLayout.clock(3_600_000))
    }

    @Test
    fun aSectionPlayedTwiceShowsOnePass() {
        val c = chart(CHART.replace("\"start\": 2, \"end\": 4, \"repeat_of\": 0", "\"start\": 2, \"end\": 4, \"times\": 2"))
        val layout = ChordChartLayout(score(16, 16, 16, 16), c)
        assertEquals(2, c.sections[1].times)
        assertEquals(2..2, layout.blocks[1].bars)
        assertEquals(2..3, layout.blocks[1].allBars)
        // The second pass lights the bar of the first
        assertEquals(2, layout.shownBar(3, folded = true))
        assertEquals(3, layout.shownBar(3, folded = false))
        // Times that don't divide the bars: all of them shown
        val odd = chart(CHART.replace("\"start\": 2, \"end\": 4, \"repeat_of\": 0", "\"start\": 1, \"end\": 4, \"times\": 2")
            .replace("\"start\": 0, \"end\": 2}", "\"start\": 0, \"end\": 1}"))
        assertEquals(1..3, ChordChartLayout(score(16, 16, 16, 16), odd).blocks[1].bars)
    }

    @Test
    fun barsOutsideSectionsGetABlockOfTheirOwn() {
        val c = chart(CHART.replace("\"start\": 0, \"end\": 2", "\"start\": 1, \"end\": 2"))
        val layout = ChordChartLayout(score(16, 16, 16, 16), c)
        assertEquals(listOf(null, 0, 1), layout.blocks.map { it.section })
        assertEquals(listOf(0..0, 1..1, 2..3), layout.blocks.map { it.bars })
        assertEquals(2, layout.barAt(4_100))
    }

    companion object {
        /** Four bars of 4/4 at 2 s each (a quarter is 500 ms): an intro, then a verse that repeats it, in its own key. */
        val CHART = """{"metered": true,
            "key": {"tonic": "D", "pc": 2, "mode": "major", "fifths": 2,
                    "relative": {"tonic": "B", "pc": 11, "mode": "minor", "fifths": 2}},
            "tempo": {"bpm": 96, "min": 88, "max": 104, "steady": false},
            "meter": [4, 4],
            "chords": [{"root": "D", "root_pc": 2, "quality": "", "simple": ""},
                       {"root": "G", "root_pc": 7, "quality": "maj7", "simple": ""},
                       {"root": "D", "root_pc": 2, "quality": "", "simple": "", "bass": "F#", "bass_pc": 6}],
            "changes": [{"measure": 0, "start": 0, "seconds": 0, "chord": null},
                        {"measure": 0, "start": 8, "seconds": 1.0, "chord": 0},
                        {"measure": 1, "start": 16, "seconds": 2.0, "chord": 1},
                        {"measure": 1, "start": 28, "seconds": 3.5, "chord": 2},
                        {"measure": 3, "start": 48, "seconds": 6.0, "chord": 0}],
            "sections": [{"name": "intro", "number": 0, "group": 0, "start": 0, "end": 2},
                         {"name": "verse", "number": 1, "group": 0, "start": 2, "end": 4, "repeat_of": 0,
                          "key": {"tonic": "E", "pc": 4, "mode": "major", "fifths": 4}}]}"""
    }
}
