package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.sheet.GeneratedSongs.Music
import com.lumenchord.pianoweave.sheet.GeneratedSongs.Words
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetersTest {

    private fun score(vararg meters: Pair<Int, Int>): SheetScore {
        var at = 0
        return SheetScore("Song", 0, false, 4, meters.mapIndexed { i, m ->
            val length = m.first * 16 / m.second
            SheetMeasure(i + 1, at, length, at * 125L, m.takeIf { i == 0 || meters[i - 1] != m }).also { at += length }
        }, emptyList(), meters.sumOf { it.first * 16 / it.second } * 125L)
    }

    private fun layout(score: SheetScore, vararg changes: Pair<Int, Int>, meter: Pair<Int, Int> = score.measures[0].time!!) = ChordChartLayout(score, ChordChart(
        true, ChartKey("C", 0, false, 0), null, null, meter,
        listOf("C" to 0, "F" to 5, "G" to 7).map { (n, pc) -> ChartChord(n, pc, "", "", null, null) },
        changes.map { (step, chord) -> ChartChange(score.measureAt(step.toFloat()), step, step * 125L, chord) }, emptyList(), unitIsBars = true
    ))

    @Test
    fun `beats are what a player counts`() {
        assertEquals(listOf(1, 1, 1), Meters.groups(3 to 4))
        assertEquals(listOf(1, 1), Meters.groups(2 to 2))
        assertEquals(listOf(3, 3), Meters.groups(6 to 8))
        assertEquals(listOf(3, 3, 3, 3), Meters.groups(12 to 8))
        assertEquals(5, Meters.groups(5 to 4).size)
        assertEquals(listOf(2, 2, 3), Meters.groups(7 to 8))
        assertEquals(listOf(1, 1, 1), Meters.groups(3 to 8))
        for (unit in listOf(1, 2, 4, 8, 16)) for (count in 1..64) assertEquals("$count/$unit", count, Meters.groups(count to unit).sum())
    }

    @Test
    fun `an odd metre is counted the way its chords change`() {
        assertEquals(listOf(2, 2, 3), Meters.grouping(7 to 8, listOf(0, 4, 0, 4)))
        assertEquals(listOf(3, 2, 2), Meters.grouping(7 to 8, listOf(0, 3, 0, 5, 3)))
        assertEquals(listOf(2, 3), Meters.grouping(5 to 8, listOf(0, 0)))
        assertEquals(listOf(3, 2), Meters.grouping(5 to 8, listOf(3)))
        assertEquals(listOf(3, 3), Meters.grouping(6 to 8, listOf(1, 2)))
    }

    @Test
    fun `six eight has two beats, and a chord between them a place of its own`() {
        val bars = layout(score(6 to 8, 6 to 8), 0 to 0, 6 to 1, 12 to 2, 16 to 0).bars
        assertArrayEquals(intArrayOf(0, 1), bars[0].cells)
        assertEquals(2, bars[0].beats)
        // The second bar's change on the third eighth: after beat 1, and beat 2 a dot
        assertArrayEquals(intArrayOf(2, 0, ChordChartLayout.HOLD), bars[1].cells)
        assertArrayEquals(booleanArrayOf(true, false, true), bars[1].onBeat)
        assertEquals(listOf(1, 1, 2), bars[1].cells.indices.map { bars[1].beatNumber(it) })
        assertEquals(16, bars[1].stepOf(1))
        assertEquals(16 * 125L, bars[1].msOf(1))
        assertEquals(listOf(0, 1, 2), listOf(12 * 125L, 17 * 125L, 18 * 125L).map(bars[1]::cellAt))
    }

    @Test
    fun `a metre is said only in a song that changes it, where it changes`() {
        assertTrue(layout(score(3 to 4, 3 to 4), 0 to 0).bars.none { it.showsMeter })
        val score = score(4 to 4, 4 to 4, 3 to 4, 4 to 4)
        val mixed = layout(score, 0 to 0)
        assertEquals(listOf(true, false, true, true), mixed.bars.map { it.showsMeter })
        assertEquals("4/4, 3/4", ChartText.meters(score, mixed.chart))
        // In words with chords over them the bar's chord is named again, for the metre to stand by
        assertEquals(listOf(0, 2, 3), SongbookPlan.line(mixed, null, listOf(0, 1, 2, 3), emptyList()).chords.map { it.cell!!.bar })
    }

    @Test
    fun `every song's beats follow its metre, whatever it is`() {
        for (music in Music.entries.filter { it != Music.FREE && it != Music.HUGE }) for (seed in 0..4) {
            val song = GeneratedSongs.song(Words.NONE, music, seed)
            val bars = song.layout.bars
            assertEquals("${song.name} changes", song.chart.changes.map { it.start }, bars.flatMap { b -> b.cells.indices.filter { b.changed[it] }.map(b::stepOf) })
            for (b in bars) {
                assertTrue(song.name, b.starts.toList() == b.starts.distinct().sorted() && b.starts.first() == 0 && b.starts.last() < b.length)
                if (music.meter != null) assertTrue(song.name, b.onBeat.all { it })
                for (k in b.cells.indices) assertEquals(song.name, k, b.cellAt(b.msOf(k)))
            }
        }
    }
}
