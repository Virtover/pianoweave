package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.cloud.SongSidecarsTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Chord edits: an overlay anchored to the song's timeline (a beat's grid step, or a time without bars), never to a
 * change's index. The chart shows them, playback still finds its bar and chord, a chart made again keeps them, and
 * edits merge, reset and undo as the user's sections do.
 */
class ChordEditsTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("chord-edits").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    /** Four bars of 4/4 (16 steps), 125 ms a step: a bar is 2 s. */
    private fun score(bars: Int = 4): SheetScore {
        val measures = (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        return SheetScore("t", 0, false, 4, measures, emptyList(), bars * 2_000L)
    }

    private val chart = ChordChartParser.parse(ChordChartTest.CHART, 4)!!
    private val unmetered = ChordChartParser.parse(ChordChartTest.CHART.replace("\"metered\": true", "\"metered\": false"), 4)!!
    private val em = EditedChord(4, "m", null)
    private fun text(layout: ChordChartLayout) = layout.bars.map { layout.barText(it, false, 0, "N.C.") }

    @Test
    fun anEditStandsOnItsBeat() {
        // Written a little after beat 3 of bar 3: on beat 3
        val edits = ChordEdits(true, listOf(ChordEdit(41, em, 1)))
        val (layout, moved) = ChordChartLayout.shown(score(), chart, null, edits)
        assertFalse(moved)
        assertEquals("| D/F# . Em . |", text(layout)[2])
        assertEquals(40, ChordEdits.snapToBeat(score(), 41))
        assertEquals(44, ChordEdits.snapToBeat(score(), 43))
        // Its time from the score's own map, as the bar's
        assertEquals(5_000L, layout.chart.changes.first { it.start == 40 }.ms)
    }

    @Test
    fun anEditReplacesOrRemovesTheChangeAtItsPlace() {
        val replaced = ChordChartLayout.shown(score(), chart, null, ChordEdits(true, listOf(ChordEdit(16, em, 1)))).first
        assertEquals("| Em . . D/F# |", text(replaced)[1])
        // Removed: the chord before goes on
        val removed = ChordChartLayout.shown(score(), chart, null, ChordEdits(true, listOf(ChordEdit(28, null, 1)))).first
        assertEquals("| Gmaj7 . . . |", text(removed)[1])
        assertEquals("| Gmaj7 . . . |", text(removed)[2])
        // Moved: removed at one place, written at another
        val moved = ChordEdits(true, listOf(ChordEdit(28, null, 1), ChordEdit(36, EditedChord(2, "", 6), 1)))
        assertEquals("| Gmaj7 D/F# . . |", text(ChordChartLayout.shown(score(), chart, null, moved).first)[2])
    }

    @Test
    fun playbackFindsItsBarAndChordOnAnEditedChart() {
        val edited = ChordChartLayout.shown(score(), chart, null, ChordEdits(true, listOf(ChordEdit(40, em, 1)))).first
        // The bar is found by time, as before; the edit doesn't move it
        assertEquals(2, edited.barAt(4_100))
        assertEquals(2, edited.barAt(5_100))
        // Transposed: the edit moves with the rest
        assertEquals("| E/G# . F#m . |", edited.barText(edited.bars[2], false, 2, "N.C."))
        // Without bars: a chord added at a time is the one sounding from it
        val loose = ChordChartLayout.shown(score(), unmetered, null, ChordEdits(false, listOf(ChordEdit(2_500, em, 1)))).first
        val at = loose.changeAt(2_600)
        assertEquals(4, loose.chart.chords[loose.chart.changes[at].chord!!].rootPc)
        assertEquals(7, loose.chart.chords[loose.chart.changes[loose.changeAt(2_100)].chord!!].rootPc)
    }

    @Test
    fun aChartMadeAgainKeepsTheEditsByPlace() {
        val edits = ChordEdits(true, listOf(ChordEdit(40, em, 1)))
        // Another chart of the same song: other changes, other chord table order
        val again = ChordChartParser.parse(ChordChartTest.CHART.replace("\"start\": 28, \"seconds\": 3.5, \"chord\": 2", "\"start\": 24, \"seconds\": 3.0, \"chord\": 0"), 4)!!
        val layout = ChordChartLayout.shown(score(), again, null, edits).first
        assertEquals("| D . Em . |", text(layout)[2])
        // A shorter song now: an edit past its end goes to its last beat, and that is said
        val (short, moved) = ChordChartLayout.shown(score(2), chart, null, edits)
        assertTrue(moved)
        assertEquals("| Gmaj7 . . Em |", text(short)[1])
    }

    @Test
    fun linesAndSectionsWithoutBarsKeepTheirTimes() {
        val byChanges = ChordChartParser.parse(ChordChartTest.CHART
            .replace("\"metered\": true", "\"metered\": false, \"section_unit\": \"changes\", \"lines\": [[0, 3], [3, 5]]")
            .replace("\"start\": 0, \"end\": 2}", "\"start\": 0, \"end\": 3}")
            .replace("\"start\": 2, \"end\": 4, \"repeat_of\": 0", "\"start\": 3, \"end\": 5, \"repeat_of\": 0"), 4)!!
        assertEquals(listOf(0 until 3, 3 until 5), byChanges.lines)
        assertEquals(2, byChanges.sections.size)
        // A chord added at 2.5 s falls in the first line and section, and both keep the rest
        val layout = ChordChartLayout.shown(score(), byChanges, null, ChordEdits(false, listOf(ChordEdit(2_500, em, 1)))).first
        assertEquals(2, layout.lineBlocks.size)
        assertEquals(3, layout.lineBlocks[0].lines.single().size)
        assertEquals(2, layout.lineBlocks[1].lines.single().size)
        assertEquals(listOf(0 until 4, 4 until 6), layout.sections.map { it.start until it.end })
    }

    @Test
    fun editsMergeResetAndUndo() {
        val a = ChordEdits(true, listOf(ChordEdit(16, em, 100)))
        val b = ChordEdits(true, listOf(ChordEdit(16, EditedChord(9, "m7", null), 200), ChordEdit(40, em, 150)))
        val merged = a.merge(b)
        assertEquals(EditedChord(9, "m7", null), merged.edits.first { it.position == 16 }.chord)
        assertEquals(merged, b.merge(a))
        // One place given back to the chart outlasts an older edit there
        val reverted = merged.reverted(16, 300)
        assertEquals("| Gmaj7 . . D/F# |", text(ChordChartLayout.shown(score(), chart, null, reverted.merge(b)).first)[1])
        // A reset outlasts older edits from anywhere, and syncs as one
        val reset = merged.reset(400)
        assertTrue(reset.isEmpty())
        assertTrue(reset.merge(b).isEmpty())
        assertTrue(b.merge(reset).isEmpty())
        // Undone: the edits again, newer than the reset
        val undone = reset.restored(merged, 500)
        assertEquals(2, undone.merge(reset).edits.count { !it.revert })
        // Undoing an edit leaves its place to the chart on every device
        val before = ChordEdits(true, listOf(ChordEdit(40, em, 100)))
        val after = before.with(ChordEdit(16, em, 200))
        val back = after.restored(before, 300)
        assertEquals(text(ChordChartLayout.shown(score(), chart, null, before).first), text(ChordChartLayout.shown(score(), chart, null, back.merge(after)).first))
        assertEquals(ChordEdits.parse(back.toJson()), back)
    }

    @Test
    fun editsMeetThroughDriveAndBadOnesAreRejected() {
        val song = SongSidecarsTest.PLAIN
        val content = SongContent(null, song)
        val key = SongFileStore.songKey(song)
        fun device(name: String) = chordEditSidecars(SongFileStore(File(dir, name)))
        device("a").write(key, ChordEdits(true, listOf(ChordEdit(16, em, 100))))
        device("b").write(key, ChordEdits(true, listOf(ChordEdit(40, em, 200))))
        val drive = SongSidecars.split(SongSidecars.attach(song, device("a").read(content)))
        assertEquals(SongSidecars.Taken.STORED, device("b").take(content, drive.sidecars.single()))
        assertEquals(listOf(16, 40), device("b").read(key)!!.edits.map { it.position })
        assertNull(ChordEdits.parse("""{"version":1,"unit":"steps","edits":[{"position":-1,"at":1}]}"""))
        assertNull(ChordEdits.parse("""{"version":1,"unit":"steps","edits":[{"position":1,"root_pc":13,"quality":"","at":1}]}"""))
        assertNull(ChordEdits.parse("""{"version":1,"unit":"steps","edits":[{"position":1,"root_pc":1,"quality":"13b9","at":1}]}"""))
        assertNull(ChordEdits.parse("[]"))
        assertTrue(ChordEdits.isNewer("""{"version":2}"""))
    }
}
