package com.lumenchord.pianoweave.sheet

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumenchord.pianoweave.sheet.GeneratedSongs.Music
import com.lumenchord.pianoweave.sheet.GeneratedSongs.Words
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Generated songs of every kind ([GeneratedSongs]) set in real type: on phones and tablets, upright and on their side, in
 * large text, and on paper. Nothing is cut off, overlaps or is left out, bars are equally wide, and no page is nearly
 * empty. What each song breaks is listed together, not the first alone. With `-e keep true` the PDFs are kept in the
 * app's external cache, to be read on a computer.
 */
@RunWith(AndroidJUnit4::class)
class ChartPagesInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val problems = LinkedHashMap<String, MutableList<String>>()
    private val ink = SongbookColors(Color.Black, Color.Black, Color.Black, Color.Black, Color.Black, Color.Transparent, Color.Transparent, Color.Black, Color.Black, Color.Black, Color.White)

    private fun check(rule: String, isKept: Boolean, on: () -> String) { if (!isKept) problems.getOrPut(rule) { ArrayList() } += on() }
    private fun report() = assertTrue(problems.entries.joinToString("\n") { (rule, on) -> "$rule: ${on.size}, e.g. ${on.take(4).joinToString(" | ")}" }, problems.isEmpty())

    private fun songs(seeds: IntRange) = Words.entries.asSequence().flatMap { w -> Music.entries.asSequence().filter { it != Music.HUGE && it.meter == null || w in listOf(Words.NONE, Words.CHORUS, Words.FULL) }
        .flatMap { m -> (if (m == Music.HUGE) 0..0 else seeds).asSequence().map { GeneratedSongs.song(w, m, it) } } }

    @Test
    fun everythingFitsTheScreen() {
        for (song in songs(0..1)) for (simple in listOf(false, true)) for (words in if (song.lyrics.isEmpty()) listOf(false) else listOf(false, true)) for (above in if (words) listOf(false, true) else listOf(false)) {
            val layout = ChordChartLayout(song.score, song.chart, song.chart.sections, if (words) song.lyrics else emptyList()).merged(simple)
            val over = !layout.chart.metered || above
            val sections = SongbookPlan.sections(layout, words, over) { false }
            for ((sizes, rooms) in listOf(SongbookSizes.PHONE to listOf(332f, 740f), SongbookSizes.TABLET to listOf(360f, 740f, 1_180f))) for (scale in listOf(1f, 1.3f, 2f)) {
                val density = Density(2f, scale)
                val painter = SongbookPainter(TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr), density, sizes, ink, "N.C.")
                for (dp in rooms) {
                    val room = dp * 2f
                    val on = { "${song.name} simple=$simple over=$over words=$words $dp dp x$scale" }
                    val set = painter.song(layout, sections, room, simple, 1, null, over, atEnd = false, isWide = dp > 500f)
                    for (s in sections) {
                        val name = painter.section(layout, s, "Interlude 2", set, room, simple, 1)
                        val rows = painter.rows(layout, s, set, name, room, simple, 1)
                        check("bars in order", rows.flatMap { it.bars }.distinct() == s.lines.flatMap { it.bars }.distinct(), on)
                        check("words in order", rows.flatMap { it.lyrics } == s.lines.flatMap { it.lyrics }, on)
                        for ((i, row) in rows.withIndex()) row(painter, layout, set, row, if (i == 0 && name.isInline && over) name.inlineRoom else room, simple, scale, on)
                    }
                }
            }
        }
        report()
    }

    private fun row(painter: SongbookPainter, layout: ChordChartLayout, set: SongbookPainter.SongSet, row: SongbookLine, room: Float, simple: Boolean, fontScale: Float, on: () -> String) {
        val grid = set.gridOf(row)
        if (grid == null) {
            val line = painter.over(layout, row, row.lyrics.firstOrNull()?.let { layout.lyrics[it].text }, room, simple, 1, plain = set.plain)
            check("chords of the line all set", line.chords.size == row.chords.size, on)
            check("line within the width", line.width <= room + 1f) { "${on()} ${line.width} of $room: ${row.lyrics.firstOrNull()?.let { layout.lyrics[it].text }}" }
            for (c in 1 until line.chords.size) if (line.flow.chordRow[c] == line.flow.chordRow[c - 1])
                check("chords over words apart", line.flow.chordX[c] >= line.flow.chordX[c - 1] + line.chords[c - 1].size.width + 1f || line.flow.chordX[c - 1] >= line.flow.chordX[c] + line.chords[c].size.width + 1f, on)
            check("chords within the width", line.flow.chordX.all { it >= -0.5f } && line.flow.wordX.all { it >= -0.5f }, on)
            val words = line.words.indices.filter { line.words[it] != null }
            for ((v, w) in words.zipWithNext()) if (line.flow.wordRow[w] == line.flow.wordRow[v]) {
                val (a, b) = if (line.flow.wordX[v] <= line.flow.wordX[w]) v to w else w to v
                check("words apart", line.flow.wordX[b] >= line.flow.wordX[a] + line.words[a]!!.size.width - 1f, on)
                check("words in reading order", (a == v) != Songbook.isRtl(layout.lyrics[row.lyrics.first()].text), on)
            }
            if (row.lyrics.isNotEmpty()) check("every word written", line.words.filterNotNull().joinToString("") { it.layoutInput.text.text } == layout.lyrics[row.lyrics.first()].text.replace(" ", ""), on)
            return
        }
        val left = if (set.isBare(row)) 0f else set.wordsRoom
        for (bars in grid.rows(row.bars)) check("bars within the width", left + grid.width * bars.size <= room + 1f) { "${on()} $left + ${bars.size} x ${grid.width} of $room" }
        for (b in row.bars) {
            val bar = grid.bars.getValue(b)
            val ends = bar.tokens.indices.filter { bar.texts[it] != null || bar.shown?.get(it) != false }
                .map { i -> bar.edges(i).let { e -> if (bar.texts[i] != null) e else ((e.start + e.endInclusive) / 2).let { it - 2.5f..it + 2.5f } } to (bar.texts[i] != null) }
            for ((x, y) in ends.zipWithNext()) check(if (x.second && y.second) "chords in a bar apart" else "dots apart from chords", x.first.endInclusive <= y.first.start) { "${on()} bar $b of ${bar.tokens.size} at ${bar.scale}" }
            check("chords within their bar", ends.filter { it.second }.all { it.first.endInclusive <= grid.width + 1f }) { "${on()} bar $b of ${bar.tokens.size} at ${bar.scale}: ${ends.last().first.endInclusive} of ${grid.width}" }
            // Larger text may be set smaller again, not below the usual size's own least. Three or four names such as C#m7b5/G#
            // in one bar beside the words of a narrow phone are set as small as it takes: apart and whole comes first
            val names = bar.texts.filterNotNull()
            val isExtreme = names.size >= 3 && names.sumOf { it.layoutInput.text.length } > 18
            check("chords readable", bar.scale * fontScale >= if (isExtreme) 0.4f else 0.5f) { "${on()} bar $b of ${bar.tokens.size} at ${bar.scale}" }
        }
        for (l in row.lyrics) {
            val text = painter.wrapped(layout.lyrics[l].text, (set.wordsRoom - painter.px(painter.sizes.wordsGap)).toInt())
            check("words within their column", !text.didOverflowWidth, on)
            for (n in 0 until text.lineCount - 1) text.getLineEnd(n).let { at -> layout.lyrics[l].text.let { t ->
                check("no word broken", t.take(at).substringAfterLast(' ').length + t.drop(at).substringBefore(' ').length > 16 || t[at - 1].isWhitespace() || t[at].isWhitespace() || t[at].code > 0x3000) { "${on()} \"${t.take(at).takeLast(12)}|${t.drop(at).take(12)}\"" }
            } }
        }
    }

    @Test
    fun everyPageIsWellFilled() {
        val folder = File(context.externalCacheDir, "charts").apply { deleteRecursively(); mkdirs() }
        val isKept = InstrumentationRegistry.getArguments().getString("keep") == "true"
        for ((n, song) in songs(0..0).withIndex()) for (position in if (song.lyrics.isEmpty()) listOf(null) else listOf(null, ChordPosition.BESIDE, ChordPosition.ABOVE)) {
            val simple = n % 3 == 1
            val fold = n % 2 == 1
            val layout = ChordChartLayout(song.score, song.chart, song.chart.sections, if (position == null) emptyList() else song.lyrics)
            val pages = ChordChartPages(context, layout, simple, fold, position ?: ChordPosition.BESIDE, n % 5 - 2, PdfHeader(if (song.name.startsWith("FULL STEADY")) LONG_TITLE else song.name, "Generated", "C major", null, "Piano Weave"))
            val on = { "${song.name} $position simple=$simple short=$fold, ${pages.count} pages" }
            for (p in 0 until pages.count) {
                // A quarter of a page's height at least is used, but by a song that is all on it
                val rows = inkRows(pages, p)
                check("nothing past the margins", rows.clear) { "${on()} page ${p + 1}" }
                if (pages.count > 1) check("no page nearly empty", rows.used >= if (p == pages.count - 1) 0.12f else 0.4f) { "${on()} page ${p + 1} ${rows.used}" }
            }
            if (isKept) File(folder, "${song.name.replace(' ', '-')}-${position ?: "OFF"}${if (simple) "-simple" else ""}${if (fold) "-short" else ""}").let {
                File("$it.pdf").writeBytes(pages.write())
                File("$it.txt").writeText(layout.lyrics.joinToString("\n") { l -> l.text })
            }
        }
        if (!isKept) folder.deleteRecursively()
        report()
    }

    @Test
    fun sheetMusicStaysOnItsPages() {
        val folder = File(context.externalCacheDir, "sheets").apply { deleteRecursively(); mkdirs() }
        val isKept = InstrumentationRegistry.getArguments().getString("keep") == "true"
        for (words in Words.entries) for (music in listOf(Music.STEADY, Music.ODD_METRES, Music.TINY)) {
            val song = GeneratedSongs.song(words, music, 0)
            val score = GeneratedSongs.withNotes(song, 0)
            val title = if (words == Words.FULL) LONG_TITLE else song.name
            val pages = SheetPages(context, score, PdfHeader(title, "Generated", "C major", null, "Piano Weave"), if (song.lyrics.isEmpty()) null else SheetLyrics.of(score, song.lyrics))
            for (p in 0 until pages.count) check("nothing past the margins", inkRows(pages, p).clear) { "${song.name} page ${p + 1} of ${pages.count}" }
            if (isKept) File(folder, "${song.name.replace(' ', '-')}.pdf").writeBytes(pages.write())
        }
        if (!isKept) folder.deleteRecursively()
        report()
    }

    private class Ink(val clear: Boolean, val used: Float)

    /** Where page [number] has ink: whether its sides are [Ink.clear], and the part of its height down to the last of the music. */
    private fun inkRows(pages: PdfPages, number: Int): Ink {
        val bitmap = pages.bitmap(number, PdfPages.WIDTH)
        val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
        fun isInk(x: Int, y: Int) = (pixels[y * bitmap.width + x] and 0xFF) < 200
        val side = 42
        val clear = (0 until bitmap.height).none { y -> (0 until side).any { isInk(it, y) || isInk(bitmap.width - 1 - it, y) } }
        val bottom = PdfPages.HEIGHT - PdfPages.MARGIN.toInt()
        val last = (bottom - 1 downTo 0).firstOrNull { y -> (side until bitmap.width - side).any { isInk(it, y) } } ?: 0
        bitmap.recycle()
        return Ink(clear, (last - PdfPages.MARGIN) / (bottom - PdfPages.MARGIN))
    }

    private companion object {
        const val LONG_TITLE = "A very long title that goes on and on, with every performer and the place it was recorded in (Live at the Generated Hall, remastered, 4K) and then some more"
    }
}
