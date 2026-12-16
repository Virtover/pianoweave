package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The chart cut in a songbook's lines, and lines set in rows and columns. */
class SongbookPlanTest {

    private fun chord(root: String, pc: Int) = ChartChord(root, pc, "", "", null, null)

    /** [bars] bars of 4/4, half a second a beat, a chord on every bar's first beat, and one on the last beat of bar 1. */
    private fun layout(bars: Int, sections: List<ChartSection>, lyrics: List<LyricLine> = emptyList(), metered: Boolean = true): ChordChartLayout {
        val measures = (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        val changes = (0 until bars).map { ChartChange(it, it * 16, it * 2_000L, it % 2) } + ChartChange(0, 12, 1_500, 1)
        val chart = ChordChart(metered, ChartKey("C", 0, false, 0), null, null, 4 to 4, listOf(chord("C", 0), chord("G", 7)), changes.sortedBy { it.ms }, sections)
        return ChordChartLayout(SheetScore("", 0, false, 4, measures, emptyList(), bars * 2_000L), chart, sections, lyrics)
    }

    private fun section(name: String, start: Int, end: Int, repeatOf: Int? = null, times: Int = 1, group: Int = 0) =
        ChartSection(name, 0, group, start, end, repeatOf, null, times)

    private val verse = listOf(LyricLine(0, "Morning light is breaking", 1_900), LyricLine(4_000, "Over the hills", 5_900))

    @Test
    fun withoutWordsASectionIsOneLineOfItsBars() {
        val plan = SongbookPlan.sections(layout(8, listOf(section("verse", 0, 4), section("chorus", 4, 8))), words = false, above = false) { false }
        assertEquals(listOf(listOf(0, 1, 2, 3), listOf(4, 5, 6, 7)), plan.map { it.lines.single().bars })
        assertEquals(8_000L, plan[0].lines[0].endMs)
        // Every change, at its beat
        assertEquals(listOf(0L, 1_500L, 2_000L, 4_000L, 6_000L), plan[0].lines[0].chords.map { it.ms })
        assertEquals(ChordChartLayout.Cell(0, 3), plan[0].lines[0].chords[1].cell)
    }

    @Test
    fun withWordsALineToEachAndItsChords() {
        val plan = SongbookPlan.sections(layout(4, listOf(section("verse", 0, 4)), verse), words = true, above = true) { false }
        val lines = plan.single().lines
        assertEquals(listOf(listOf(0), listOf(1)), lines.map { it.lyrics })
        assertEquals(listOf(listOf(0, 1), listOf(2, 3)), lines.map { it.bars })
        assertEquals(listOf(3, 2), lines.map { it.chords.size })
    }

    @Test
    fun lyricLinesSharingBarsAreLinesOfTheirOwnOnlyWithChordsAbove() {
        val close = listOf(LyricLine(0, "one"), LyricLine(1_400, "two"))
        val layout = layout(2, listOf(section("verse", 0, 2)), close)
        assertEquals(listOf(listOf(0, 1)), SongbookPlan.sections(layout, words = true, above = false) { false }.single().lines.map { it.lyrics })
        val lines = SongbookPlan.sections(layout, words = true, above = true) { false }.single().lines
        assertEquals(listOf(listOf(0), listOf(1)), lines.map { it.lyrics })
        // Each change once, with the words it is sung to
        assertEquals(listOf(listOf(0L), listOf(1_500L, 2_000L)), lines.map { l -> l.chords.map { it.ms } })
    }

    @Test
    fun repeatsFoldToTheirNameUnlessTheirWordsDiffer() {
        val sections = listOf(section("verse", 0, 4), section("verse", 4, 8, repeatOf = 0))
        assertTrue(SongbookPlan.sections(layout(8, sections), words = false, above = false) { true }[1].nameOnly)
        val same = verse + verse.map { it.copy(startMs = it.startMs + 8_000, endMs = null) }
        assertTrue(SongbookPlan.sections(layout(8, sections, same), words = true, above = false) { true }[1].nameOnly)
        val other = verse + LyricLine(8_000, "Something else entirely") + LyricLine(12_000, "in the second verse")
        assertTrue(SongbookPlan.sections(layout(8, sections, other), words = true, above = false) { true }.none { it.nameOnly })
        assertTrue(SongbookPlan.sections(layout(8, sections, same), words = true, above = false) { false }.none { it.nameOnly })
    }

    @Test
    fun passesPlayedInARowFoldToOne() {
        val plan = SongbookPlan.sections(layout(8, listOf(section("bridge", 0, 8, times = 2))), words = false, above = false) { true }.single()
        assertTrue(plan.onePass)
        assertEquals(listOf(0, 1, 2, 3), plan.lines.single().bars)
    }

    @Test
    fun flowKeepsChordsApartAndWordsWhole() {
        val random = Random(5)
        repeat(400) {
            val words = List(random.nextInt(1, 9)) { "abcdefghij".take(random.nextInt(1, 10)) }.joinToString(" ")
            val chords = List(random.nextInt(0, 7)) { random.nextLong(0, 4_000) }.sorted()
            val pieces = Songbook.pieces(words, 0, 4_000, chords)
            val room = 120f
            val flow = Songbook.flow(pieces, { pieces[it].text.length * 7f }, { 24f }, 10f, room)
            for (i in 1 until pieces.size) {
                val before = i - 1
                if (flow.row[i] == flow.row[before]) {
                    assertTrue(flow.x[i] >= flow.x[before] + pieces[before].text.length * 7f - 0.01f)
                    if (pieces[before].chord != null) assertTrue(flow.x[i] >= flow.x[before] + 34f - 0.01f)
                } else {
                    assertEquals(flow.row[before] + 1, flow.row[i])
                    assertEquals(0f, flow.x[i])
                    // Never in the middle of a word
                    assertTrue(pieces[before].text.isEmpty() || pieces[before].text.endsWith(' ') || pieces[i].text.isEmpty())
                }
            }
        }
    }

    @Test
    fun columnsHoldEveryItemInOrderAndNeverEndWithAName() {
        val random = Random(8)
        repeat(400) {
            val heights = List(random.nextInt(1, 60)) { random.nextFloat() * 40f + 10f }
            val headings = heights.indices.filter { it == 0 || random.nextInt(6) == 0 }.toSet()
            val spreads = Songbook.spreads(heights, headings, 300f)
            val columns = spreads.flatMap { listOf(it.first, it.second) }
            assertEquals(heights.indices.toList(), columns.flatMap { it.toList() })
            for (c in columns) if (!c.isEmpty()) {
                assertTrue(c.sumOf { heights[it].toDouble() } <= 300.01)
                if (c.last < heights.lastIndex && c.first != c.last) assertTrue(c.last !in headings || c.last + 1 in headings)
            }
        }
        // A short song shared out at a section's start
        assertEquals(listOf((0 until 3) to (3 until 6)), Songbook.spreads(List(6) { 10f }, setOf(0, 3), 300f))
    }

    @Test
    fun everyBarLineFallsOnASlotsEdge() {
        val random = Random(11)
        repeat(400) {
            val lines = List(random.nextInt(1, 14)) { List(random.nextInt(1, 7)) { random.nextFloat() * 200f + 30f } }
            val slots = Songbook.slots(lines, 250f)
            assertTrue(slots.room <= 250.01f)
            for (bars in lines) {
                val rows = slots.rows(bars)
                assertEquals(bars.indices.toList(), rows.flatMap { it.toList() })
                // No bar is wider than its slots, no row than the column
                for (w in bars) assertTrue(slots.span(w) * slots.width >= w - 0.6f)
                for (r in rows) assertTrue(r.sumOf { slots.span(bars[it]) } <= slots.count)
            }
            // A normal bar takes one slot
            val widths = lines.flatten()
            assertTrue(widths.count { slots.span(it) == 1 } * 2 >= widths.size)
            assertTrue(Songbook.slotsUsed(slots, lines) in 1..slots.count)
        }
    }

    @Test
    fun aWideBarTakesWholeSlotsAndTheColumnIsNoWiderThanItsRows() {
        val lines = listOf(listOf(60f, 60f), listOf(50f, 60f), listOf(110f), listOf(40f))
        val slots = Songbook.slots(lines, 250f)
        assertEquals(60f, slots.width, 0.01f)
        assertEquals(listOf(1, 2, 1), listOf(60f, 110f, 40f).map { slots.span(it) })
        assertEquals(2, Songbook.slotsUsed(slots, lines))
    }

    @Test
    fun fourBarsCutInTwos() {
        assertEquals(listOf(0..1, 2..3), Songbook.Slots(50f, 3).rows(List(4) { 50f }))
        assertEquals(listOf(0..3), Songbook.Slots(50f, 4).rows(List(4) { 50f }))
        assertEquals(listOf(0..3, 4..7), Songbook.Slots(50f, 6).rows(List(8) { 50f }))
        assertEquals(listOf(0..2, 3..4), Songbook.Slots(50f, 3).rows(List(5) { 50f }))
        assertEquals(listOf(0..0, 1..2), Songbook.Slots(50f, 3).rows(listOf(140f, 50f, 50f)))
    }

    @Test
    fun aLineOverTwoRowsLeavesNoWordAlone() {
        val words = "Over the hills and far away we sing it all day long to"
        val pieces = Songbook.pieces(words, 0, 4_000, listOf(0, 2_000))
        val width = { i: Int -> pieces[i].text.length * 7f }
        val flow = Songbook.balancedFlow(pieces, width, { 20f }, 10f, 350f)
        assertEquals(2, flow.rows)
        val ends = (0..1).map { r -> pieces.indices.filter { flow.row[it] == r }.maxOf { flow.x[it] + width(it) } }
        assertTrue(ends[1] > ends[0] * 0.6f)
    }

    @Test
    fun wordsHeardAlmostTheSameAreTheSame() {
        assertTrue(Songbook.sameWords("Sing it with me, over the hills today", "sing it with me over the hill today"))
        assertTrue(!Songbook.sameWords("Sing it with me", "Morning light is breaking"))
        assertTrue(!Songbook.sameWords("", "Sing"))
        assertTrue(Songbook.sameWords("", ""))
    }

    @Test
    fun evenBarsPutEachBeatInItsColumn() {
        // 4/4, 3/4 and 6/8: as many columns as beats
        for (beats in listOf(4, 3, 6)) {
            val tokens = List(beats) { if (it == 0) Songbook.Chord(0, 0) else Songbook.Dot(it) }
            val bar = Songbook.evenBar(tokens, { 12f }, 10f + beats * 30f, 10f, 9f)
            assertEquals(List(beats) { 10f + it * 30f }, bar.xs.toList())
            assertTrue(bar.shown.all { it })
        }
    }

    @Test
    fun inAnEvenBarWhatFollowsAChordKeepsClearOfIt() {
        val random = Random(3)
        repeat(400) {
            val beats = random.nextInt(2, 7)
            val tokens = List(beats) { if (it == 0 || random.nextBoolean()) Songbook.Chord(it, 0) else Songbook.Dot(it) }
            val widths = List(beats) { random.nextFloat() * 70f + 8f }
            val bar = Songbook.evenBar(tokens, { widths[it] }, 170f, 10f, 9f)
            var end = -9f
            for (i in tokens.indices) if (bar.shown[i]) {
                assertTrue(bar.xs[i] >= end + 9f - 0.01f && bar.xs[i] >= 10f + i * 160f / beats - 0.01f)
                if (tokens[i] is Songbook.Chord) end = bar.xs[i] + widths[i]
            }
            assertEquals(end, bar.end, 0.01f)
        }
        // A dot a chord reaches over, or nearly, is left out; the chord after it stands on its beat
        val long = Songbook.evenBar(listOf(Songbook.Chord(0, 0), Songbook.Dot(1), Songbook.Chord(2, 0), Songbook.Chord(3, 0)), { 62f }, 170f, 10f, 9f)
        assertEquals(listOf(true, false, true, true), long.shown.toList())
        assertEquals(listOf(10f, 90f, 161f), listOf(long.xs[0], long.xs[2], long.xs[3]))
    }

    @Test
    fun aSongTakesFourTwoOrOneBarsToALine() {
        assertEquals(listOf(4, 2, 1, 1), listOf(80f, 120f, 200f, 900f).map { bar -> Songbook.evenPerLine { it * bar <= 340f } })
    }

    @Test
    fun chordsWithoutBarsStandInFourColumns() {
        val plain = Songbook.fourColumns(List(6) { 20f }, 320f, 9f)
        assertEquals(listOf(0f, 80f, 160f, 240f, 0f, 80f), plain.x.toList())
        assertEquals(listOf(0, 0, 0, 0, 1, 1), plain.row.toList())
        // A wide one moves the next one right, or down where there is no room
        val wide = Songbook.fourColumns(listOf(100f, 20f, 100f, 100f), 320f, 9f)
        assertEquals(listOf(0f, 109f, 160f, 0f), wide.x.toList())
        assertEquals(1, wide.row[3])
    }

    @Test
    fun barsWithoutWordsAreOneStretchCutInRows() {
        val layout = layout(12, listOf(section("verse", 0, 12)), listOf(LyricLine(16_000, "Morning light is breaking", 18_000)))
        for (above in listOf(false, true)) {
            val lines = SongbookPlan.sections(layout, words = true, above = above) { false }.single().lines
            assertTrue(lines.zipWithNext().none { (a, b) -> a.lyrics.isEmpty() && b.lyrics.isEmpty() })
            assertEquals((0 until 12).toList(), lines.flatMap { it.bars })
            val rows = SongbookPlan.rows(layout, lines.first()) { it.chunked(4) }
            assertTrue(rows.all { it.bars.size <= 4 && it.lyrics.isEmpty() })
            assertEquals(lines.first().bars, rows.flatMap { it.bars })
            assertEquals(lines.first().chords.map { it.ms }, rows.flatMap { r -> r.chords.map { it.ms } })
        }
    }

    @Test
    fun withoutBarsRowsHoldFourChords() {
        val layout = layout(7, emptyList(), metered = false)
        val rows = SongbookPlan.sections(layout, words = false, above = true) { false }.flatMap { s -> s.lines.flatMap { SongbookPlan.rows(layout, it) { b -> b.chunked(1) } } }
        assertEquals(listOf(4, 4), rows.map { it.chords.size })
        assertEquals(rows[1].startMs, rows[0].endMs)
    }
}
