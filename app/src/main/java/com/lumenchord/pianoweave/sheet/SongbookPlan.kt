package com.lumenchord.pianoweave.sheet

/**
 * A line of the chart as a songbook writes it: the lyric lines on it ([lyrics], indices of [ChordChartLayout.lyrics])
 * and its music: [bars] with a steady tempo, and the chords changing on it ([chords], over the words when the chart is
 * written above them). It is played from [startMs] to [endMs].
 */
class SongbookLine(
    val section: Int?,
    val bars: List<Int>,
    val lyrics: List<Int>,
    val chords: List<Change>,
    val startMs: Long,
    val endMs: Long
) {
    /** A chord changing at [ms]: at [cell] of the bars, or the chart's change [change] without bars; [chord] as a cell names it. */
    class Change(val ms: Long, val chord: Int, val cell: ChordChartLayout.Cell?, val change: Int)

    /** Stays with the line as others come and go. */
    val key: String get() = "${bars.firstOrNull() ?: chords.firstOrNull()?.change ?: 0}/${lyrics.firstOrNull() ?: -1}"
}

/** A section of the chart ([section], or none) and its lines; [nameOnly]: a repeat written by its name; [onePass]: one pass of several. */
class SongbookSection(val section: Int?, val lines: List<SongbookLine>, val nameOnly: Boolean = false, val onePass: Boolean = false) {
    val hasWords: Boolean get() = lines.any { it.lyrics.isNotEmpty() }
}

/** The chart cut in the lines a songbook writes ([Songbook]); plain code, checked by `SongbookPlanTest`. */
object SongbookPlan {
    /** A chord changing this close before a line is sung belongs to it. */
    private const val SLACK_MS = 250L

    /**
     * [words]: a line to each lyric line or so, else a section's bars together; [above]: for chords over the words,
     * every lyric line a line of its own. [folded] sections are written by their name when they repeat another's bars
     * (and its words, where the words are shown), or as one pass of the several played in a row.
     */
    fun sections(layout: ChordChartLayout, words: Boolean, above: Boolean, folded: (Int) -> Boolean): List<SongbookSection> {
        val all = if (!layout.chart.metered) unmetered(layout, words) else metered(layout, words, above)
        return all.map { s ->
            val section = s.section?.let { layout.sections.getOrNull(it) } ?: return@map s
            if (!folded(s.section)) return@map s
            val original = section.repeatOf
            if (original != null) {
                val text = { of: SongbookSection? -> of?.lines.orEmpty().flatMap { it.lyrics }.joinToString(" ") { layout.lyrics[it].text } }
                if (!words || Songbook.sameWords(text(s), text(all.firstOrNull { it.section == original }))) return@map SongbookSection(s.section, s.lines, nameOnly = true)
            }
            if (section.times > 1 && section.passLength != section.end - section.start && !s.hasWords) {
                val until = section.start + section.passLength
                val lines = if (layout.chart.metered) s.lines.mapNotNull { l ->
                    l.bars.filter { it < until }.takeIf { it.isNotEmpty() }?.let { line(layout, s.section, it, emptyList()) }
                } else s.lines.filter { it.chords.first().change < until }
                return@map SongbookSection(s.section, lines, onePass = true)
            }
            s
        }
    }

    /** A line without words as its rows: its bars as [cut] cuts them, or four chords without bars. A line with words is itself. */
    fun rows(layout: ChordChartLayout, line: SongbookLine, cut: (List<Int>) -> List<List<Int>>): List<SongbookLine> = when {
        line.lyrics.isNotEmpty() -> listOf(line)
        line.bars.isNotEmpty() -> cut(line.bars).map { line(layout, line.section, it, emptyList()) }
        else -> line.chords.chunked(4).let { rows ->
            rows.mapIndexed { i, c -> SongbookLine(line.section, emptyList(), emptyList(), c, if (i == 0) line.startMs else c.first().ms, rows.getOrNull(i + 1)?.first()?.ms ?: line.endMs) }
        }
    }

    internal fun line(layout: ChordChartLayout, section: Int?, bars: List<Int>, lyrics: List<Int>): SongbookLine {
        val chords = bars.flatMap { b ->
            val bar = layout.bars[b]
            bar.cells.indices.filter { bar.changed[it] }.map { k ->
                SongbookLine.Change(bar.startMs + (bar.endMs - bar.startMs) * k / bar.cells.size, bar.cells[k], ChordChartLayout.Cell(b, k), -1)
            }
        }
        return SongbookLine(section, bars, lyrics, chords, layout.bars[bars.first()].startMs, layout.bars[bars.last()].endMs)
    }

    private fun metered(layout: ChordChartLayout, words: Boolean, above: Boolean): List<SongbookSection> {
        if (!words) return layout.blocks.map { SongbookSection(it.section, listOf(line(layout, it.section, it.allBars.toList(), emptyList()))) }
        val out = ArrayList<Pair<Int?, MutableList<SongbookLine>>>()
        for (row in layout.lyricRows) {
            if (out.isEmpty() || out.last().first != row.section) out += row.section to ArrayList()
            val lines = out.last().second
            // Bars without words one after another are one stretch of music, across the whole width
            if (row.lyrics.isEmpty() && lines.lastOrNull()?.lyrics?.isEmpty() == true) {
                lines += line(layout, row.section, lines.removeAt(lines.lastIndex).bars + row.bars, emptyList())
                continue
            }
            val line = line(layout, row.section, row.bars.toList(), row.lyrics)
            lines += if (above) split(layout, line) else listOf(line)
        }
        return out.map { (section, lines) -> SongbookSection(section, lines) }
    }

    private fun unmetered(layout: ChordChartLayout, words: Boolean): List<SongbookSection> {
        val changes = layout.chart.changes
        val lines = layout.lineBlocks.flatMap { b -> b.lines.map { b.section to it } }
        val out = ArrayList<Pair<Int?, MutableList<SongbookLine>>>()
        for ((i, entry) in lines.withIndex()) {
            val (section, indices) = entry
            if (out.isEmpty() || out.last().first != section) out += section to ArrayList()
            val chords = indices.map { SongbookLine.Change(changes[it].ms, changes[it].chord!!, null, it) }
            val end = lines.getOrNull(i + 1)?.let { changes[it.second.first()].ms } ?: layout.score.endMs
            out.last().second += split(layout, SongbookLine(section, emptyList(), if (words) layout.lineLyrics[indices.first()].orEmpty() else emptyList(), chords, changes[indices.first()].ms, end))
        }
        return out.map { (section, l) -> SongbookSection(section, l) }
    }

    /** [line] cut where each of its lyric lines starts, its chords with the words they change on. */
    private fun split(layout: ChordChartLayout, line: SongbookLine): List<SongbookLine> {
        if (line.lyrics.size < 2) return listOf(line)
        val starts = line.lyrics.map { layout.lyrics[it].startMs }
        val of = line.chords.groupBy { c -> starts.indexOfLast { it <= c.ms + SLACK_MS }.coerceAtLeast(0) }
        return line.lyrics.mapIndexed { i, lyric ->
            SongbookLine(line.section, line.bars, listOf(lyric), of[i].orEmpty(),
                if (i == 0) line.startMs else maxOf(starts[i], line.startMs), if (i + 1 < starts.size) maxOf(starts[i + 1], line.startMs) else line.endMs)
        }
    }
}
