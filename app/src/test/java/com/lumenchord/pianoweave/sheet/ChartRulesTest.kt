package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.sheet.GeneratedSongs.Music
import com.lumenchord.pianoweave.sheet.GeneratedSongs.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * What always holds of a chart, whatever the song ([GeneratedSongs]), its lyrics and the choices: nothing lost, written
 * twice or out of order. How it fills a screen or page is checked with real type by `ChartPagesInstrumentedTest`.
 */
class ChartRulesTest {
    private fun songs() = Words.entries.flatMap { w -> Music.entries.flatMap { m -> (0 until if (m == Music.HUGE) 1 else 6).map { GeneratedSongs.song(w, m, it) } } }

    @Test
    fun everyLineBarAndChordIsWrittenOnceAndInOrder() {
        for (song in songs()) for (simple in listOf(false, true)) {
            val layout = song.layout.merged(simple)
            for (words in if (song.lyrics.isEmpty()) listOf(false) else listOf(false, true)) for (above in listOf(false, true)) for (editing in listOf(false, true)) {
                val on = "${song.name} simple=$simple words=$words above=$above editing=$editing"
                val lines = SongbookPlan.sections(layout, words, above, editing) { false }.flatMap { it.lines }
                assertEquals(on, if (words) layout.lyrics.indices.toList() else emptyList<Int>(), lines.flatMap { it.lyrics })
                assertEquals(on, layout.bars.indices.toList(), lines.flatMap { it.bars }.distinct())
                assertEquals(on, lines.map { it.startMs }.sorted(), lines.map { it.startMs })
                assertTrue(on, lines.all { it.endMs >= it.startMs })
                // Beside the words every bar is drawn once; over them every chord that changes is
                if (layout.chart.metered && !above) assertEquals(on, layout.bars.size, lines.sumOf { it.bars.size })
                val changes = layout.bars.flatMap { b -> b.changed.indices.filter { b.changed[it] }.map { ChordChartLayout.Cell(b.index, it) } }
                // Named again at the start of a line, a chord isn't changing there: only the line's first may be one of those
                fun changing(line: SongbookLine) = line.chords.filterIndexed { i, c -> i > 0 || c.ms != line.startMs && line.lyrics.none { l -> layout.lyrics[l].startMs == c.ms } || c.cell != null && layout.bars[c.cell!!.bar].let { b -> b.changed[c.cell!!.beat] } }
                if (layout.chart.metered) {
                    val drawn = lines.flatMap(::changing).mapNotNull { it.cell }
                    assertTrue(on, changes.filter { it !in drawn }.isEmpty())
                } else {
                    val named = layout.chart.changes.indices.filter { layout.chart.changes[it].chord != null }
                    assertTrue(on, lines.flatMap { it.chords }.map { it.change }.containsAll(named.filter { i -> i == 0 || layout.chart.changes[i - 1].chord != layout.chart.changes[i].chord }))
                }
                // Chords without bars: each section names the one it starts on, also where it goes on from the section before
                if (above && !editing && words) for (section in SongbookPlan.sections(layout, words, above, editing) { false }) {
                    val first = section.lines.first()
                    if (section.hasWords && layout.chart.metered && layout.chordAt(ChordChartLayout.Cell(first.bars.first(), 0)) >= 0) assertTrue("$on section ${section.section}", first.chords.first().ms <= first.startMs + Songbook.START_MS)
                }
                for (line in lines) assertEquals(on, line.chords.map { it.ms }.sorted(), line.chords.map { it.ms })
            }
        }
    }

    @Test
    fun repeatsShortLoseNoWordsThatDiffer() {
        for (song in songs()) for (above in listOf(false, true)) {
            if (song.name.startsWith(Words.SCRIPTS.name)) continue
            val layout = song.layout
            val full = SongbookPlan.sections(layout, true, above) { false }
            val short = SongbookPlan.sections(layout, true, above) { true }
            assertEquals(song.name, full.map { it.section }, short.map { it.section })
            // Every word here is its own, so a section with words is never only named
            assertTrue(song.name, short.none { it.nameOnly && full[short.indexOf(it)].hasWords })
            assertEquals(song.name, full.flatMap { it.lines }.flatMap { it.lyrics }, short.filter { !it.nameOnly }.flatMap { it.lines }.flatMap { it.lyrics })
        }
    }

    @Test
    fun pagesHoldEveryRowOnceWithinTheirRoom() {
        val random = Random(11)
        repeat(3_000) { n ->
            val items = ArrayList<Songbook.PageItem>()
            for (section in 0 until random.nextInt(1, 14)) {
                val named = random.nextInt(8) > 0
                if (named) items += Songbook.PageItem(section, 13f, 12f, isHeading = true, hasMusic = random.nextInt(4) == 0)
                repeat(random.nextInt(if (named) 0 else 1, if (n % 10 == 0) 60 else 12)) { items += Songbook.PageItem(section, random.nextInt(12, 60).toFloat(), 2f) }
            }
            val columns = random.nextInt(1, 3)
            val room = { page: Int -> if (page == 0) 300f else 380f }
            val pages = Songbook.pages(items, columns, wholeSections = random.nextBoolean(), again = { 13f }, room = room)
            assertEquals("$n", items.indices.toList(), pages.flatten().flatMap { it.items.toList() })
            assertTrue("$n", pages.all { it.size in 1..columns && it.all { c -> !c.items.isEmpty() } })
            pages.forEachIndexed { p, page ->
                for (c in page) {
                    val used = c.items.sumOf { (items[it].height + if (it == c.items.first) 0f else items[it].gap).toDouble() } + if (c.isContinued) 13 else 0
                    assertTrue("$n page $p: $used of ${room(p)}", used <= room(p) + 0.5)
                    // A section's name is never left alone under its column
                    if (c.items.last < items.lastIndex) assertTrue("$n page $p", !items[c.items.last].isHeading || items[c.items.last].hasMusic || items[c.items.last + 1].section != items[c.items.last].section)
                }
            }
            // Only the last page may be part empty: what starts the next would not have fitted
            for (p in 0 until pages.size - 1) {
                val last = pages[p].last()
                val used = last.items.sumOf { (items[it].height + items[it].gap).toDouble() }
                assertTrue("$n page $p of ${pages.size} holds $used", pages[p].size == columns && used > room(p) * 0.3 || items.drop(last.items.last + 1).takeWhile { it.section == items[last.items.last + 1].section }.sumOf { (it.height + it.gap).toDouble() } > room(p) * 0.4)
            }
        }
    }

    @Test
    fun pastedWordsAreAllKeptInOrder() {
        val random = Random(3)
        repeat(500) { n ->
            val words = List(random.nextInt(1, 160)) { "line $it ends" }
            val timings = List(random.nextInt(0, 30)) { random.nextLong(0, 200_000) }.distinct()
            val extra = List(random.nextInt(0, 20)) { it * 4_000L }
            val pasted = Lyrics.paste(words.joinToString("\n"), timings, extra)
            assertEquals("$n", words.joinToString(" "), pasted.joinToString(" ") { it.text })
            assertEquals("$n", pasted.map { it.startMs }.distinct().sorted(), pasted.map { it.startMs })
        }
    }
}
