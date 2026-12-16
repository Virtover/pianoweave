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
            val text = List(random.nextInt(1, 9)) { "abecedifog".take(random.nextInt(1, 10)) }.joinToString(" ")
            val chords = List(random.nextInt(0, 7)) { random.nextLong(0, 4_500) }.sorted()
            val words = Songbook.words(text, 0, 4_000, chords)
            fun wide(w: Int) = words[w].text.trim().length * 7f
            val flow = Songbook.flow(words, { w, spaced -> wide(w) + if (spaced && words[w].text.endsWith(' ')) 7f else 0f }, { _, letter -> letter * 7f }, { 24f }, 10f, 120f)
            for (w in 1 until words.size) {
                if (flow.wordRow[w] == flow.wordRow[w - 1]) assertTrue(flow.wordX[w] >= flow.wordX[w - 1] + wide(w - 1) - 0.01f)
                else { assertEquals(flow.wordRow[w - 1] + 1, flow.wordRow[w]); assertEquals(0f, flow.wordX[w]) }
            }
            for (c in 1 until chords.size) if (flow.chordRow[c] == flow.chordRow[c - 1]) assertTrue(flow.chordX[c] >= flow.chordX[c - 1] + 34f - 0.01f)
            for ((w, word) in words.withIndex()) for ((k, c) in word.chords.withIndex()) {
                assertEquals(flow.wordRow[w], flow.chordRow[c])
                assertTrue(flow.chordX[c] >= flow.wordX[w] + word.at[k] * 7f - 0.01f)
            }
        }
    }

    @Test
    fun aChordReachesOverTheNextWordButTwoPushIt() {
        fun xs(vararg ms: Long) = Songbook.words("I just", 0, 1_000, ms.toList()).let { words ->
            Songbook.flow(words, { w, spaced -> words[w].text.trim().length * 7f + if (spaced) 7f else 0f }, { _, letter -> letter * 7f }, { 30f }, 10f, 400f)
        }
        assertEquals(listOf(0f, 14f), xs(0).wordX.toList())
        // The next word has its own chord: both clear
        assertEquals(listOf(0f, 40f), xs(0, 400).wordX.toList())
        // Two over one word, and the next starts after them
        val two = Songbook.Word("I ", listOf(0, 1), listOf(0, 0))
        assertEquals(listOf(0f, 80f), Songbook.flow(listOf(two, Songbook.Word("just")), { _, _ -> 14f }, { _, _ -> 0f }, { 30f }, 10f, 400f).wordX.toList())
    }

    /** A song with [chords] (indices) changing at their ms. */
    private fun named(bars: Int, changes: List<Pair<Long, Int>>, chords: List<ChartChord>, sections: List<ChartSection>, lyrics: List<LyricLine>, metered: Boolean = true): ChordChartLayout {
        val measures = (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        val chart = ChordChart(metered, ChartKey("C", 0, false, 0), null, null, 4 to 4, chords, changes.map { (ms, c) -> ChartChange((ms / 2_000).toInt(), (ms / 125).toInt(), ms, c) }, sections,
            unitIsBars = metered, lines = if (metered) emptyList() else listOf(0 until changes.size))
        return ChordChartLayout(SheetScore("", 0, false, 4, measures, emptyList(), bars * 2_000L), chart, sections, lyrics)
    }

    private val minors = listOf(ChartChord("Bb", 10, "m", "m", null, null), ChartChord("Bb", 10, "m7", "m", "Ab", 8), ChartChord("Eb", 3, "m7", "m", null, null))

    @Test
    fun chordsThatReadTheSameAreOne() {
        val full = named(4, listOf(0L to 0, 500L to 1, 1_500L to 1, 4_000L to 2), minors, listOf(section("verse", 0, 4)), emptyList())
        val simple = full.merged(true)
        assertEquals(listOf(0L, 4_000L), simple.chart.changes.map { it.ms })
        // Its beats hold the chord, and the next bar still names it
        assertEquals(listOf(0, ChordChartLayout.HOLD, ChordChartLayout.HOLD, ChordChartLayout.HOLD), simple.bars[0].cells.toList())
        assertEquals(0, simple.bars[1].cells[0])
        assertEquals(listOf(0L, 500L, 4_000L), full.merged(false).chart.changes.map { it.ms })
        // Without bars the sections and lines follow the changes that are left, each with its first
        val free = named(4, listOf(0L to 0, 500L to 1, 2_000L to 1, 3_000L to 0, 4_000L to 2), minors, listOf(section("verse", 0, 2), section("chorus", 2, 5)), emptyList(), metered = false).merged(true)
        assertEquals(listOf(0L, 2_000L, 4_000L), free.chart.changes.map { it.ms })
        assertEquals(listOf(0 to 1, 1 to 3), free.sections.map { it.start to it.end })
        assertEquals(listOf(listOf(listOf(0)), listOf(listOf(1, 2))), free.lineBlocks.map { it.lines })
    }

    @Test
    fun aLineOfWordsBeginsWithTheChordItStartsOn() {
        val lyrics = listOf(LyricLine(0, "Morning light is breaking", 3_900), LyricLine(4_000, "Over the hills", 7_900))
        val layout = named(8, listOf(0L to 0, 6_000L to 2), minors, listOf(section("verse", 0, 4), section("outro", 4, 8)), lyrics)
        val plan = SongbookPlan.sections(layout, words = true, above = true) { false }
        assertEquals(listOf(listOf(0L to 0), listOf(4_000L to 0, 6_000L to 2)), plan[0].lines.map { l -> l.chords.map { it.ms to it.chord } })
        // Bars without words too: the chord they go on with
        assertEquals(listOf(8_000L to 2), plan[1].lines.single().chords.map { it.ms to it.chord })
        // In hand, the changes alone; a line without any keeps the beat it can be changed at
        val editing = SongbookPlan.sections(layout, words = true, above = true, editing = true) { false }
        assertEquals(listOf(listOf(0L), listOf(6_000L)), editing[0].lines.map { l -> l.chords.map { it.ms } })
        assertEquals(ChordChartLayout.Cell(4, 0), editing[1].lines.single().chords.single().cell)
        // Beside the words the bars say it
        assertEquals(1, SongbookPlan.sections(layout, words = true, above = false) { false }[0].lines[1].chords.size)
    }

    @Test
    fun aRowOfChordsIsCutWithItsTimes() {
        val layout = layout(4, listOf(section("intro", 0, 4)))
        val line = SongbookPlan.sections(layout, words = false, above = false) { false }.single().lines.single()
        val rows = SongbookPlan.rows(line, listOf(0..1, 2..4))
        assertEquals(listOf(0L to 2_000L, 2_000L to 8_000L), rows.map { it.startMs to it.endMs })
        assertEquals(listOf(listOf(0), listOf(1, 2, 3)), rows.map { it.bars })
        assertEquals(2, rows.map { it.key }.toSet().size)
    }

    /** Sections of [lines] lines each, under a name each, every row [height] high. */
    private fun pageItems(lines: List<Int>, height: (Int) -> Float = { 10f }): List<Songbook.PageItem> {
        val out = ArrayList<Songbook.PageItem>()
        for ((s, n) in lines.withIndex()) {
            out += Songbook.PageItem(s, 8f, 6f, isHeading = true)
            repeat(n) { out += Songbook.PageItem(s, height(out.size), 2f) }
        }
        return out
    }

    private fun heightOf(items: List<Songbook.PageItem>, c: Songbook.PageColumn) =
        (if (c.isContinued) 10f + items[c.items.first].gap else 0f) + c.items.sumOf { (items[it].height + if (it > c.items.first) items[it].gap else 0f).toDouble() }.toFloat()

    @Test
    fun pagesHoldEveryLineOnceInOrder() {
        val random = Random(8)
        repeat(400) {
            val sections = List(random.nextInt(0, 14)) { random.nextInt(1, 12) }
            val items = pageItems(sections) { random.nextInt(5, 30).toFloat() }
            for (columns in 1..2) {
                val pages = Songbook.pages(items, columns, wholeSections = columns == 2, again = { 10f }) { if (it == 0) 130f else 150f }
                assertEquals(items.indices.toList(), pages.flatten().flatMap { c -> c.items.toList() })
                for ((p, page) in pages.withIndex()) for (c in page) {
                    assertTrue(page.size <= columns && !c.items.isEmpty())
                    assertTrue(heightOf(items, c) <= (if (p == 0) 130f else 150f) + 0.01f)
                    // The name over a section's lines again, and never with fewer than two under it, or all
                    val first = items[c.items.first]
                    assertEquals(c.items.first > 0 && !first.isHeading, c.isContinued)
                    val name = c.items.lastOrNull { i -> items[i].isHeading }
                    if (name != null && name >= c.items.last - 1) assertEquals(sections[items[name].section], c.items.last - name)
                }
            }
        }
        assertTrue(Songbook.pages(emptyList(), 2, true, { 10f }) { 100f }.isEmpty())
    }

    @Test
    fun musicLongAfterTheWordsIsAStretchOfItsOwn() {
        // Words on the first two of sixteen bars: they keep a line of four, the rest is music without words
        val layout = layout(16, listOf(section("verse", 0, 16)), listOf(LyricLine(0, "Morning light is breaking", 3_900)))
        for (above in listOf(true, false)) {
            val lines = SongbookPlan.sections(layout, words = true, above = above) { false }.single().lines
            assertEquals(listOf(4, 12), lines.map { it.bars.size })
            assertEquals(listOf(listOf(0), emptyList<Int>()), lines.map { it.lyrics })
            assertEquals(listOf(false, true), lines.map(SongbookPlan::isLong))
            assertTrue(SongbookPlan.rows(layout, lines[1], inBars = true) { it.chunked(8) }.let { rows -> rows.map { it.bars.size } == listOf(8, 4) && rows.all { it.inBars } })
        }
        // A few bars more stay with their words
        val short = layout(7, listOf(section("verse", 0, 7)), listOf(LyricLine(0, "Morning light is breaking", 3_900)))
        assertEquals(7, SongbookPlan.sections(short, words = true, above = false) { false }.single().lines.first().bars.size)
    }

    @Test
    fun noLineStandsAloneAtABreak() {
        val random = Random(5)
        repeat(400) {
            val sections = List(random.nextInt(1, 14)) { random.nextInt(1, 12) }
            val items = pageItems(sections)
            for (columns in 1..2) {
                val parts = Songbook.pages(items, columns, wholeSections = columns == 2, again = { 10f }) { 130f }.flatten().flatMap { c ->
                    c.items.groupBy { items[it].section }.map { (s, rows) -> s to rows.count { !items[it].isHeading } }
                }
                // A section's part has two lines at least, unless it is the whole section
                for ((s, lines) in parts) assertTrue("$sections: $lines of section $s", lines >= 2 || lines == sections[s])
            }
        }
    }

    @Test
    fun columnsTakeSmallerTypeBeforeOneIsLeft() {
        assertEquals(1f, Songbook.columnType(listOf(100f, 100f, 100f), 100f))
        // One in five may take two rows
        assertEquals(1f, Songbook.columnType(List(16) { 90f } + List(4) { 200f }, 100f))
        assertEquals(0.95f, Songbook.columnType(List(16) { 104f } + List(4) { 80f }, 100f))
        assertEquals(0.9f, Songbook.columnType(List(16) { 110f } + List(4) { 80f }, 100f))
        assertEquals(null, Songbook.columnType(List(16) { 120f } + List(4) { 80f }, 100f))
    }

    @Test
    fun aBarBeforeTheFirstWordsLeadsTheirLine() {
        val sung = listOf(LyricLine(2_000, "Morning light is breaking", 3_900), LyricLine(4_000, "Over the hills", 5_900))
        val one = layout(4, listOf(section("verse", 0, 4)), sung)
        val lines = SongbookPlan.sections(one, words = true, above = true) { false }.single().lines
        assertEquals(listOf(listOf(0), listOf(1)), lines.map { it.lyrics })
        assertEquals(0, lines[0].bars.first())
        assertEquals(0L, lines[0].startMs)
        // Two bars stay a line of their own; editing, so does one, for words to be added to it
        assertTrue(SongbookPlan.sections(one, words = true, above = true, editing = true) { false }.single().lines.first().lyrics.isEmpty())
        val later = layout(6, listOf(section("verse", 0, 6)), sung.map { LyricLine(it.startMs + 2_000, it.text, it.endMs!! + 2_000) })
        assertTrue(SongbookPlan.sections(later, words = true, above = true) { false }.single().lines.first().lyrics.isEmpty())
        // The chord the words begin on is over the first, the one before it ahead of them
        val words = Songbook.words("Morning light", 2_000, 4_000, listOf(0L, 1_000L))
        assertEquals(listOf("" to listOf(0), "Morning " to listOf(1), "light" to emptyList<Int>()), words.map { it.text to it.chords })
    }

    @Test
    fun aLastPageIsBalancedAndSectionsStayWhole() {
        // Two alike: one to a column
        assertEquals(listOf(listOf(Songbook.PageColumn(0..4, false), Songbook.PageColumn(5..9, false))), Songbook.pages(pageItems(listOf(4, 4)), 2, true, { 10f }) { 500f })
        // The second would be cut near the column's end: it starts the next one
        val whole = Songbook.pages(pageItems(listOf(6, 6, 8, 8)), 2, true, { 10f }) { 110f }
        assertEquals(listOf(0..6, 7..13), whole.first().map { it.items })
        // But not where half the column would stay empty
        assertTrue(Songbook.pages(pageItems(listOf(2, 8, 8, 8)), 2, true, { 10f }) { 110f }.first()[0].items.last > 2)
        // One long section: its name again over every column
        val long = Songbook.pages(pageItems(listOf(60)), 2, true, { 10f }) { 130f }
        assertEquals(1, long.flatten().count { !it.isContinued })
        long.last().map { heightOf(pageItems(listOf(60)), it) }.let { (a, b) -> assertTrue(kotlin.math.abs(a - b) <= 24f) }
        // A line taller than a column stands by itself rather than nowhere
        val tall = pageItems(listOf(5)) { if (it == 3) 300f else 10f }
        assertEquals(tall.indices.toList(), Songbook.pages(tall, 2, true, { 10f }) { 100f }.flatten().flatMap { it.items.toList() })
    }

    /** A busy chart: up to three long chords a bar, lines of one to three bars, as a server that hears every passing note made it. */
    private val busy = listOf(
        listOf("N.C.", "Ebm7 Ab . ."), listOf("Fm7 Bbm . .", "Ebm7 Ab . .", "Fm Bbm7/Ab . .", "Ebm . Ab ."), listOf("Bbm", "Eb7 Ab . .", "Fm Fsus4/Bb Db/Ab ."),
        listOf("Ebm/Bb Bbmadd9/C Bbm7/Ab ."), listOf("Bbm7/Ab Bbmadd9/C Bbmaj7 ."), listOf("Bbm7/Ab Bbmadd9/C Bbm7 .", "Ab/Eb . Fm ."), listOf("Bbm . Bbm7/Ab .")
    )

    /** The widths of [chart]'s bars in type [size] wide a letter. */
    private fun widths(chart: List<List<String>>, size: Float) = chart.flatten().map { bar -> 16f + bar.split(" ").sumOf { if (it == ".") 10.0 else it.length * size + 8.0 }.toFloat() }

    @Test
    fun everyBarOfASongIsAsWideAndEveryRowFilled() {
        val random = Random(11)
        repeat(400) {
            val lines = if (it == 0) busy.map { l -> l.size } else List(random.nextInt(1, 14)) { random.nextInt(1, 7) }
            val natural = if (it == 0) widths(busy, 9f) else List(lines.sum()) { random.nextFloat() * 200f + 30f }
            val room = random.nextInt(150, 900).toFloat()
            val slots = Songbook.slots(lines, natural, natural.map { w -> w * 0.75f }, room)
            // One width, one number to a row: whole columns in the room, and as small as they may be every bar fits
            assertTrue(slots.room <= room + 0.01f)
            if (slots.count > 1) assertTrue(natural.all { w -> w * 0.75f <= slots.width + 0.01f })
            if (slots.count > 2) assertTrue(natural.all { w -> w <= slots.width + 0.01f })
            for (bars in lines) {
                val rows = slots.rows(bars)
                assertEquals((0 until bars).toList(), rows.flatMap { r -> r.toList() })
                // Only a line's last row may be short
                assertTrue(rows.dropLast(1).all { r -> r.count() == slots.count })
            }
        }
    }

    /** [busy] as a chart of the server's: its chords in B flat minor's spelling, two lines of words at its end. */
    private fun busyChart(): ChordChartLayout {
        val pcs = mapOf("C" to 0, "Db" to 1, "Eb" to 3, "F" to 5, "Gb" to 6, "Ab" to 8, "Bb" to 10)
        val chords = ArrayList<ChartChord>()
        val changes = busy.flatten().flatMapIndexed { bar, text ->
            text.split(" ").mapIndexedNotNull { beat, name ->
                val match = Regex("([A-G]b?)([^/]*)(?:/(.*))?").matchEntire(name)
                if (name == ".") return@mapIndexedNotNull null
                val chord = match?.destructured?.let { (root, quality, bass) ->
                    ChartChord(root, pcs.getValue(root), quality, if (quality.startsWith("m") && !quality.startsWith("maj")) "m" else "", bass.ifEmpty { null }, pcs[bass])
                }
                ChartChange(bar, bar * 16 + beat * 4, (bar * 4 + beat) * 500L, chord?.let { c -> chords.indexOf(c).takeIf { it >= 0 } ?: chords.size.also { chords += c } })
            }
        }
        val bars = busy.flatten().size
        val measures = (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        val chart = ChordChart(true, ChartKey("Bb", 10, true, -5), null, null, 4 to 4, chords, changes, listOf(section("verse", 0, bars)))
        return ChordChartLayout(SheetScore("", -5, true, 4, measures, emptyList(), bars * 2_000L), chart, chart.sections, emptyList())
    }

    @Test
    fun aBusyChartIsSetWellWithFullAndWithSimpleNames() {
        val own = busyChart()
        for (simple in listOf(false, true)) for (semitones in listOf(0, 1, 3)) {
            val layout = own.merged(simple)
            fun name(chord: Int) = if (chord < 0) "N.C." else ChordSymbols.symbol(layout.chart.chords[chord], simple, semitones, -5)
            /** A bar's chords in type [size] of its usual: each one's edges, and the bar's width. */
            fun set(bar: Int, size: Float): Pair<List<ClosedFloatingPointRange<Float>>, Float> {
                val tokens = Songbook.tokens(layout.bars[bar].cells)
                val (xs, width) = Songbook.place(tokens, { name(it.value).length * 9f * size }, 13f * size, 9f, 0f, 8f)
                return tokens.mapIndexedNotNull { i, t -> (t as? Songbook.Chord)?.let { xs[i]..xs[i] + name(it.value).length * 9f * size } } to width
            }
            val bars = layout.bars.indices.toList()
            val slots = Songbook.slots(busy.map { it.size }, bars.map { set(it, 1f).second }, bars.map { set(it, 0.75f).second }, 330f)
            for (bar in bars) {
                val size = generateSequence(1f) { it - 0.05f }.first { set(bar, it).second <= slots.width }
                if (slots.count > 1) assertTrue(size >= 0.74f)
                for ((a, b) in set(bar, size).first.zipWithNext()) assertTrue(b.start >= a.endInclusive + 9f - 0.01f)
                // No chord twice running, and every beat sounds what it did
                val named = layout.bars[bar].cells.filter { it != ChordChartLayout.HOLD }.map(::name)
                assertTrue(named.zipWithNext().all { (a, b) -> a != b })
                for (beat in 0..3) {
                    val cell = ChordChartLayout.Cell(bar, beat)
                    val was = own.chordAt(cell).let { if (it < 0) "N.C." else ChordSymbols.symbol(own.chart.chords[it], simple, semitones, -5) }
                    assertEquals(was, name(layout.chordAt(cell)))
                }
            }
            // Short names leave room for two bars to a row where the full ones don't
            assertEquals(if (simple) 2 else 1, slots.count)
        }
    }

    @Test
    fun barsToARowAreChosenOnceForTheSong() {
        val lines = busy.map { it.size }
        fun count(room: Float, size: Float = 9f) = widths(busy, size).let { w -> Songbook.slots(lines, w, w.map { it * 0.75f }, room) }
        // A tablet: two, its widest bar set a little smaller; wide enough: four; a phone: one
        val widest = widths(busy, 9f).max()
        assertEquals(2, count(widest * 1.6f).count)
        assertEquals(widest * 0.8f, count(widest * 1.6f).width, 0.01f)
        assertEquals(4, count(widest * 4f).count)
        assertEquals(1, count(widest * 1.4f).count)
        // Two fit as they are: no wider than they need
        assertEquals(widest, count(widest * 3f).width, 0.01f)
        // Lines of one bar leave no empty column
        assertEquals(1, Songbook.slots(listOf(1, 1), listOf(50f, 60f), listOf(40f, 45f), 500f).count)
        assertEquals(listOf(0..1, 2..2), Songbook.Slots(50f, 2).rows(3))
    }

    @Test
    fun aLineOverTwoRowsLeavesNoWordAlone() {
        val words = "Over the hills and far away we sing it all day long to"
        val set = Songbook.words(words, 0, 4_000, listOf(0, 2_000))
        val width = { i: Int -> set[i].text.length * 7f }
        val flow = Songbook.balancedFlow(set, { i, _ -> width(i) }, { _, letter -> letter * 7f }, { 20f }, 10f, 350f)
        assertEquals(2, flow.rows)
        val ends = (0..1).map { r -> set.indices.filter { flow.wordRow[it] == r }.maxOf { flow.wordX[it] + width(it) } }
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
        assertEquals(listOf(0f, 80f, 160f, 240f, 0f, 80f), plain.chordX.toList())
        assertEquals(listOf(0, 0, 0, 0, 1, 1), plain.chordRow.toList())
        // A wide one moves the next one right, or down where there is no room
        val wide = Songbook.fourColumns(listOf(100f, 20f, 100f, 100f), 320f, 9f)
        assertEquals(listOf(0f, 109f, 160f, 0f), wide.chordX.toList())
        assertEquals(1, wide.chordRow[3])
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
