package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The chord view's editor: chords typed as people write them, moved by beats (across bars and sections), written,
 * removed and given back; sections split, merged, added, removed, their edges moved and their passes folded. Each is
 * an edit the chart shows at once, while the song's bars and times stay as they were.
 */
class ChartEditorTest {
    /** Four bars of 4/4 (16 steps), 125 ms a step: a bar is 2 s. */
    private fun score(bars: Int = 4): SheetScore {
        val measures = (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        return SheetScore("t", 0, false, 4, measures, emptyList(), bars * 2_000L)
    }

    private val chart = ChordChartParser.parse(ChordChartTest.CHART, 4)!!
    private fun text(layout: ChordChartLayout) = layout.bars.map { layout.barText(it, false, 0, "N.C.") }

    @Test
    fun chordsAreReadAsPeopleTypeThem() {
        assertEquals(EditedChord(6, "m7", 1), ChordInput.parse("F#m7/C#"))
        assertEquals(EditedChord(10, "maj7", null), ChordInput.parse("Bbmaj7"))
        assertEquals(EditedChord(10, "maj7", null), ChordInput.parse("B♭Δ"))
        assertEquals(EditedChord(2, "m7", null), ChordInput.parse("D-7"))
        assertEquals(EditedChord(4, "sus4", null), ChordInput.parse("esus"))
        assertEquals(EditedChord(0, "maj7", null), ChordInput.parse("CM7"))
        assertEquals(EditedChord(0, "m", null), ChordInput.parse(" C min "))
        assertEquals(EditedChord(0, "maj7", null), ChordInput.parse("CMaj7"))
        assertEquals(EditedChord(11, "dim", null), ChordInput.parse("B°"))
        assertEquals(EditedChord(9, "madd9", null), ChordInput.parse("Am(add9)"))
        for (bad in listOf("", "H", "C13", "Cm7b5", "C/", "C/X", "C/Ebm", "Q7", "C".repeat(20))) assertNull(bad, ChordInput.parse(bad))
    }

    @Test
    fun aChordTypedOnAMovedChartIsKeptInTheSongsKey() {
        // Shown two semitones up: "E" typed is the song's D
        assertEquals(EditedChord(2, "", 9), ChordInput.parse("E/B", semitones = 2))
        assertEquals(EditedChord(11, "m", null), ChordInput.parse("Cm", semitones = 1))
    }

    @Test
    fun cellsKnowTheirPlaceAndWhereAChangeStands() {
        val layout = ChordChartLayout(score(), chart)
        val bar = layout.bars[1]
        assertEquals(16, bar.stepOf(0))
        assertEquals(28, bar.stepOf(3))
        assertTrue(bar.changed[0])
        assertTrue(bar.changed[3])
        assertFalse(bar.changed[1])
        // Bar 3 names what sounds (D/F#) without a change of its own
        assertFalse(layout.bars[2].changed[0])
        assertEquals(ChordChartLayout.Cell(2, 0), layout.cellAfter(ChordChartLayout.Cell(1, 3), 1))
        assertEquals(ChordChartLayout.Cell(0, 3), layout.cellAfter(ChordChartLayout.Cell(1, 0), -1))
        assertNull(layout.cellAfter(ChordChartLayout.Cell(3, 3), 1))
        assertNull(layout.cellAfter(ChordChartLayout.Cell(0, 0), -1))
        assertEquals(2, layout.chordAt(ChordChartLayout.Cell(2, 2)))
    }

    @Test
    fun aChordMovesByBeatsAcrossBarsAndSections() {
        val layout = ChordChartLayout(score(), chart)
        // G maj7 at bar 2 beat 1, moved back a beat into bar 1 (the intro): one edit, two places
        val g = ChordEditing.of(chart.chords[1])
        val moved = ChordEditing.move(null, true, 16, layout.bars[0].stepOf(3), g, 1)
        val shown = ChordChartLayout.shown(score(), chart, null, moved).first
        assertEquals("| N.C. . D Gmaj7 |", text(shown)[0])
        assertEquals("| Gmaj7 . . D/F# |", text(shown)[1])
        // Into bar 3, the verse: across a section
        val later = ChordEditing.move(null, true, 28, layout.bars[2].stepOf(1), ChordEditing.of(chart.chords[2]), 1)
        val shownLater = ChordChartLayout.shown(score(), chart, null, later).first
        assertEquals("| Gmaj7 . . . |", text(shownLater)[1])
        assertEquals("| Gmaj7 D/F# . . |", text(shownLater)[2])
        // Bars and their times are the song's, whatever moved
        assertEquals(shown.bars.map { it.startMs }, layout.bars.map { it.startMs })
        assertEquals(1, shown.barAt(2_500))
    }

    @Test
    fun aChordMovedThereAndBackLeavesNothingBehind() {
        val em = EditedChord(4, "m", null)
        val written = ChordEditing.write(null, true, 20, em, 1)
        // On to a beat the chart has nothing at, and back: that beat is the chart's again
        val there = ChordEditing.move(written, true, 20, 24, em, 2, chartHasFrom = false)
        val back = ChordEditing.move(there, true, 24, 20, em, 3, chartHasFrom = false)
        assertFalse(ChordEditing.isEdited(back, 24))
        assertTrue(ChordEditing.isEdited(back, 20))
        assertEquals("| Gmaj7 Em . D/F# |", text(ChordChartLayout.shown(score(), chart, null, back).first)[1])
    }

    @Test
    fun chordsAreWrittenRemovedAndGivenBack() {
        val written = ChordEditing.write(null, true, 20, EditedChord(4, "m", null), 1)
        assertEquals("| Gmaj7 Em . D/F# |", text(ChordChartLayout.shown(score(), chart, null, written).first)[1])
        val removed = ChordEditing.remove(written, true, 28, 2)
        assertEquals("| Gmaj7 Em . . |", text(ChordChartLayout.shown(score(), chart, null, removed).first)[1])
        assertTrue(ChordEditing.isEdited(removed, 28))
        val back = ChordEditing.revert(removed, true, 28, 3)
        assertFalse(ChordEditing.isEdited(back, 28))
        assertEquals("| Gmaj7 Em . D/F# |", text(ChordChartLayout.shown(score(), chart, null, back).first)[1])
    }

    @Test
    fun anEditFollowsTransposition() {
        // "F#m" typed on the chart shown two semitones up is the song's Em, and shows as F#m there again
        val chord = ChordInput.parse("F#m", semitones = 2)!!
        val edits = ChordEditing.write(null, true, 20, chord, 1)
        val shown = ChordChartLayout.shown(score(), chart, null, edits).first
        assertEquals("| Gmaj7 Em . D/F# |", shown.barText(shown.bars[1], false, 0, "N.C."))
        assertEquals("| Amaj7 F#m . E/G# |", shown.barText(shown.bars[1], false, 2, "N.C."))
        assertEquals("| A F#m . E |", shown.barText(shown.bars[1], true, 2, "N.C."))
    }

    private val unmetered = ChordChartParser.parse(ChordChartTest.CHART.replace("\"metered\": true", "\"metered\": false"), 4)!!

    @Test
    fun withoutBarsAChordMovesByTheBeatGridBetweenItsNeighbours() {
        val changes = unmetered.changes
        // G at 2 s: a beat is half a second
        assertEquals(2_500L, UnmeteredEditing.moveTarget(score(), changes, 2, 1))
        assertEquals(1_500L, UnmeteredEditing.moveTarget(score(), changes, 2, -1))
        // Never onto or past D (1 s) or D/F# (3.5 s)
        assertNull(UnmeteredEditing.moveTarget(score(), changes, 2, -2))
        assertNull(UnmeteredEditing.moveTarget(score(), changes, 2, 3))
        // Off the grid: to the next beat either way
        assertEquals(2_500L, UnmeteredEditing.nextBeat(score(), 2_100, later = true))
        assertEquals(2_000L, UnmeteredEditing.nextBeat(score(), 2_100, later = false))
        val g = ChordEditing.of(unmetered.chords[1])
        val moved = ChordEditing.move(null, false, 2_000, 2_500, g, 1, chartHasFrom = true)
        val shown = ChordChartLayout.shown(score(), unmetered, null, moved).first.chart
        assertEquals(listOf(0L, 1_000L, 2_500L, 3_500L, 6_000L), shown.changes.map { it.ms })
        assertEquals("Gmaj7", ChordSymbols.symbol(shown.chords[shown.changes[2].chord!!], false, 0, 2))
    }

    @Test
    fun withoutBarsSectionsAreFoundByTime() {
        assertEquals(2, UnmeteredEditing.unitAt(unmetered, 2_000))
        assertEquals(2, UnmeteredEditing.unitAt(unmetered, 1_998))
        assertEquals(3, UnmeteredEditing.unitAt(unmetered, 2_010))
        assertEquals(5, UnmeteredEditing.unitAt(unmetered, 9_000))
        // Sections over changes: made, split, edges moved as with bars
        var l = SectionLayout(false, 5, 0, emptyList())
        l = SectionEdits.add(l, 0, 5, 1)
        l = SectionEdits.split(l, 0, 2, 2)
        l = SectionEdits.moveEdge(l, 1, start = true, delta = 1, at = 3)
        assertEquals(listOf(0 until 3, 3 until 5), l.sections.map { it.start until it.end })
        assertEquals(l, SectionLayout.parse(l.toJson()))
    }

    @Test
    fun withoutBarsALineIsCutWhereASectionStarts() {
        // Sections over changes: 1–2 and 3–4; the chords four to a line would cross the start of the second
        val sections = listOf(ChartSection("verse", 1, 0, 0, 3, null, null), ChartSection("chorus", 0, 1, 3, 5, null, null))
        val chart = ChordChart(false, unmetered.key, null, null, null, unmetered.chords, unmetered.changes, sections, unitIsBars = false)
        val blocks = ChordChartLayout(score(), chart, sections).lineBlocks
        assertEquals(listOf(0, 1), blocks.map { it.section })
        assertEquals(listOf(listOf(1, 2)), blocks[0].lines)
        assertEquals(listOf(listOf(3, 4)), blocks[1].lines)
    }

    @Test
    fun theKeysChordsAreOffered() {
        assertEquals(listOf("D", "Em", "F#m", "G", "A", "Bm"), ChordEditing.diatonic(chart.key))
        assertEquals(listOf("Cm", "Eb", "Fm", "G", "Ab", "Bb"), ChordEditing.diatonic(ChartKey("C", 0, true, -3)))
    }

    /** Intro 0–2, verse 2–6, chorus 6–10, verse 10–14 (the first verse's group), free bars 14–16. */
    private fun layout() = SectionLayout(true, 16, 0, listOf(
        UserSection(0, 2, "intro", 0, 0, 1, "", 0),
        UserSection(2, 6, "verse", 1, 1, 1, "", 0),
        UserSection(6, 10, "chorus", 0, 2, 1, "Hook", 5),
        UserSection(10, 14, "verse", 2, 1, 1, "", 0)
    ))

    private fun ranges(l: SectionLayout) = l.sections.map { it.start until it.end }

    @Test
    fun aSectionIsSplitAndMerged() {
        val split = SectionEdits.split(layout(), 2, 8, 9)
        assertEquals(listOf(0 until 2, 2 until 6, 6 until 8, 8 until 10, 10 until 14), ranges(split))
        assertEquals("Hook", split.sections[2].label)
        assertEquals("", split.sections[3].label)
        assertEquals(9, split.structureAt)
        // Not at its first bar or past it
        assertEquals(ranges(layout()), ranges(SectionEdits.split(layout(), 2, 6, 9)))
        assertEquals(ranges(layout()), ranges(SectionEdits.split(layout(), 2, 10, 9)))
        val merged = SectionEdits.mergeWithNext(split, 2, 10)
        assertEquals(ranges(layout()), ranges(merged))
        assertEquals("Hook", merged.sections[2].label)
        // The last has nothing to merge with
        assertEquals(ranges(layout()), ranges(SectionEdits.mergeWithNext(layout(), 3, 10)))
    }

    @Test
    fun sectionsAreAddedOverFreeBarsAndRemoved() {
        val added = SectionEdits.add(layout(), 14, 16, 3)
        assertEquals(14 until 16, added.sections.last().start until added.sections.last().end)
        // Over a section: nothing
        assertEquals(ranges(layout()), ranges(SectionEdits.add(layout(), 3, 5, 3)))
        val removed = SectionEdits.remove(layout(), 1, 3)
        assertEquals(listOf(0 until 2, 6 until 10, 10 until 14), ranges(removed))
        // The freed bars take a section again, up to the next one
        assertEquals(2 until 6, SectionEdits.add(removed, 2, 16, 4).sections[1].let { it.start until it.end })
    }

    @Test
    fun aSectionsEdgesMoveIntoItsNeighbours() {
        // The chorus starts a bar earlier: the verse before gives it up, and leaves its group (its chords changed)
        val earlier = SectionEdits.moveEdge(layout(), 2, start = true, delta = -1, at = 7)
        assertEquals(listOf(0 until 2, 2 until 5, 5 until 10, 10 until 14), ranges(earlier))
        assertTrue(earlier.sections[1].group != earlier.sections[3].group)
        // The last verse ends two bars later, into the free bars
        val longer = SectionEdits.moveEdge(layout(), 3, start = false, delta = 2, at = 7)
        assertEquals(10 until 16, longer.sections[3].let { it.start until it.end })
        // Never past the song, nor emptying a section
        assertEquals(ranges(layout()), ranges(SectionEdits.moveEdge(layout(), 3, start = false, delta = 3, at = 7)))
        assertEquals(ranges(layout()), ranges(SectionEdits.moveEdge(layout(), 0, start = false, delta = -2, at = 7)))
        assertEquals(ranges(layout()), ranges(SectionEdits.moveEdge(layout(), 1, start = true, delta = -2, at = 7)))
        // The intro's start moves later, leaving a free bar
        assertEquals(1 until 2, SectionEdits.moveEdge(layout(), 0, start = true, delta = 1, at = 7).sections[0].let { it.start until it.end })
    }

    @Test
    fun aSectionIsFoldedIntoPasses() {
        assertEquals(listOf(1, 2, 4), SectionEdits.timesChoices(layout(), 1))
        val folded = SectionEdits.setTimes(layout(), 1, 2, 3)
        assertEquals(2, folded.sections[1].times)
        // Shown as one pass of two bars, played twice
        val chart = ChordChartParser.parse(ChordChartTest.CHART, 16)!!
        val measures = (0 until 16).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        val score = SheetScore("t", 0, false, 4, measures, emptyList(), 32_000L)
        val shown = ChordChartLayout.shown(score, chart, folded, null).first
        val block = shown.blocks.first { it.section == 1 }
        assertEquals(2 until 4, block.bars)
        assertEquals(2 until 6, block.allBars)
        // Three passes don't divide four bars
        assertEquals(ranges(layout()), ranges(SectionEdits.setTimes(layout(), 1, 3, 3)))
        assertEquals(1, SectionEdits.setTimes(layout(), 1, 3, 3).sections[1].times)
        // Its edges moved so the passes no longer divide: one pass
        assertEquals(1, SectionEdits.moveEdge(folded, 1, start = false, delta = -1, at = 4).sections[1].times)
    }

    @Test
    fun editedLayoutsStayValidAndSync() {
        var l = layout()
        l = SectionEdits.split(l, 1, 4, 1)
        l = SectionEdits.moveEdge(l, 0, start = false, delta = 1, at = 2)
        l = SectionEdits.add(l, 14, 16, 3)
        l = SectionEdits.setTimes(l, 4, 2, 4)
        val again = SectionLayout.parse(l.toJson())
        assertEquals(l, again)
    }
}
