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
    val endMs: Long,
    /** A row of a longer stretch without words, written in bars whatever the rest is ([SongbookPlan.isLong]). */
    val inBars: Boolean = false
) {
    /** A chord changing at [ms]: at [cell] of the bars, or the chart's change [change] without bars; [chord] as a cell names it. */
    class Change(val ms: Long, val chord: Int, val cell: ChordChartLayout.Cell?, val change: Int)

    /** Stays with the line as others come and go. */
    val key: String get() = "${bars.firstOrNull() ?: chords.firstOrNull()?.change ?: 0}/${lyrics.firstOrNull() ?: -1}" + if (lyrics.isEmpty()) "/$startMs" else ""
}

/** A section of the chart ([section], or none) and its lines; [nameOnly]: a repeat written by its name; [onePass]: one pass of several. */
class SongbookSection(val section: Int?, val lines: List<SongbookLine>, val nameOnly: Boolean = false, val onePass: Boolean = false) {
    val hasWords: Boolean get() = lines.any { it.lyrics.isNotEmpty() }
}

/** The chart cut in the lines a songbook writes ([Songbook]); plain code, checked by `SongbookPlanTest`. */
object SongbookPlan {
    /** A chord changing this close before a line is sung belongs to it. */
    private const val SLACK_MS = 250L
    /** So many bars without words may be written as chords alone; more are written in bars, to be counted. */
    private const val FEW_BARS = 4
    private const val FEW_CHORDS = 8
    /** Words without an end of their own are sung at least this long, or this long a letter where that is longer. */
    private const val SUNG_MS = 8_000L
    private const val SUNG_LETTER_MS = 450L

    /** Whether [line] is music without words too long to be read as a row of chords. */
    fun isLong(line: SongbookLine): Boolean = line.lyrics.isEmpty() && line.bars.size > FEW_BARS

    /** When lyric line [lyric] is sung out, by [endMs] at the latest: its own end where the captions say, else sooner where that is long after the few words. */
    fun sungUntil(lyric: LyricLine, endMs: Long): Long =
        (lyric.endMs ?: minOf(endMs, lyric.startMs + maxOf(SUNG_MS, lyric.text.length * SUNG_LETTER_MS))).coerceIn(minOf(lyric.startMs + 1, endMs), maxOf(endMs, lyric.startMs + 1))

    /**
     * [words]: a line to each lyric line or so, else a section's bars together; [above]: for chords over the words,
     * every lyric line a line of its own. [folded] sections are written by their name when they repeat another's bars
     * (and its words, where the words are shown), or as one pass of the several played in a row. With chords over the
     * words a line names the chord it starts on, as it is read by itself; not while [editing], where each chord shown is
     * one that can be changed.
     */
    fun sections(layout: ChordChartLayout, words: Boolean, above: Boolean, editing: Boolean = false, folded: (Int) -> Boolean): List<SongbookSection> {
        val sections = cut(layout, words, above, folded)
        if (!above && layout.chart.metered || sections.none { it.hasWords }) return sections
        return sections.map { s ->
            val lines = when {
                s.hasWords -> if (editing) s.lines else led(s.lines)
                // Without bars, a long one keeps its lines: they are its phrases
                s.lines.size < 2 || !layout.chart.metered && s.lines.sumOf { it.chords.size } > FEW_CHORDS -> s.lines
                else -> listOf(joined(s.lines))
            }
            SongbookSection(s.section, lines.mapIndexed { i, it -> named(layout, it, editing, isFirst = i == 0) }, s.nameOnly, s.onePass)
        }
    }

    /** [lines] with a bar or less (without bars: a chord) before the first words put at their line's start: alone beside the section's name it would read as part of it. */
    private fun led(lines: List<SongbookLine>): List<SongbookLine> {
        val first = lines.first()
        val sung = lines.getOrNull(1)
        if (first.lyrics.isNotEmpty() || sung == null || sung.lyrics.isEmpty() || first.bars.size > 1 || first.bars.isEmpty() && first.chords.size > 1) return lines
        return listOf(SongbookLine(sung.section, first.bars + sung.bars, sung.lyrics, first.chords + sung.chords, first.startMs, sung.endMs)) + lines.drop(2)
    }

    /** [lines], none with words, as one: a chord going on from one to the next is written once. */
    private fun joined(lines: List<SongbookLine>): SongbookLine {
        val chords = ArrayList<SongbookLine.Change>()
        for (c in lines.flatMap { it.chords }) if (chords.lastOrNull()?.chord != c.chord || c.change < 0) chords += c
        return SongbookLine(lines.first().section, lines.flatMap { it.bars }, emptyList(), chords, lines.first().startMs, lines.last().endMs)
    }

    /** [line], beginning with the chord that sounds as it starts, unless one changes right then; a section's first names the one the section starts on. */
    private fun named(layout: ChordChartLayout, line: SongbookLine, editing: Boolean, isFirst: Boolean): SongbookLine {
        val first = line.chords.firstOrNull()
        // Words sung from a little after the bar line, or before it, start on what sounds then
        val sung = line.lyrics.firstOrNull()?.let { layout.lyrics[it].startMs } ?: line.startMs
        val start = if (isFirst) minOf(sung, line.startMs) else sung
        if (first != null && (editing || first.ms - start <= Songbook.START_MS)) return line
        val at = start + 1
        val change = if (layout.chart.metered) {
            val bar = layout.bars[layout.barAt(at).coerceIn(0, layout.bars.size - 1)]
            val cell = ChordChartLayout.Cell(bar.index, bar.cellAt(at))
            val sounding = layout.chordAt(cell)
            // Nothing sounds under a pickup: the chord its line's bar starts on
            val own = line.bars.firstOrNull()?.let { ChordChartLayout.Cell(it, 0) }
            if (sounding < 0 && first == null && own != null && own != cell) SongbookLine.Change(layout.bars[own.bar].startMs, layout.chordAt(own), own, -1)
            else SongbookLine.Change(start, sounding, cell, -1)
        } else {
            val index = layout.changeAt(at)
            SongbookLine.Change(start, layout.chart.changes.getOrNull(index)?.chord ?: -1, null, index)
        }
        if (change.chord < 0 || editing && change.cell == null) return line
        return SongbookLine(line.section, line.bars, line.lyrics, listOf(change) + line.chords, line.startMs, line.endMs)
    }

    private fun cut(layout: ChordChartLayout, words: Boolean, above: Boolean, folded: (Int) -> Boolean): List<SongbookSection> {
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
    fun rows(layout: ChordChartLayout, line: SongbookLine, inBars: Boolean = false, cut: (List<Int>) -> List<List<Int>>): List<SongbookLine> = when {
        line.lyrics.isNotEmpty() -> listOf(line)
        line.bars.isNotEmpty() -> cut(line.bars).map { line(layout, line.section, it, emptyList(), inBars) }
        else -> line.chords.chunked(4).let { rows ->
            rows.mapIndexed { i, c -> SongbookLine(line.section, emptyList(), emptyList(), c, if (i == 0) line.startMs else c.first().ms, rows.getOrNull(i + 1)?.first()?.ms ?: line.endMs) }
        }
    }

    /** [line], of chords alone, cut in [rows] of them. */
    fun rows(line: SongbookLine, rows: List<IntRange>): List<SongbookLine> = if (rows.size < 2) listOf(line) else rows.mapIndexed { i, r ->
        val chords = line.chords.subList(r.first, r.last + 1)
        val next = rows.getOrNull(i + 1)?.let { line.chords[it.first] }
        val bars = line.bars.filter { b -> (i == 0 || b >= chords.first().cell!!.bar) && (next == null || b < next.cell!!.bar || b == chords.first().cell!!.bar) }
        SongbookLine(line.section, bars, emptyList(), chords, if (i == 0) line.startMs else chords.first().ms, next?.ms ?: line.endMs)
    }

    internal fun line(layout: ChordChartLayout, section: Int?, bars: List<Int>, lyrics: List<Int>, inBars: Boolean = false): SongbookLine {
        val chords = bars.flatMap { b ->
            val bar = layout.bars[b]
            // A bar that says its metre names its chord again, for the metre to stand by
            bar.cells.indices.filter { bar.changed[it] || it == 0 && bar.showsMeter && bar.cells[0] >= 0 }.map { k ->
                SongbookLine.Change(bar.msOf(k), bar.cells[k], ChordChartLayout.Cell(b, k), -1)
            }
        }
        return SongbookLine(section, bars, lyrics, chords, layout.bars[bars.first()].startMs, layout.bars[bars.last()].endMs, inBars)
    }

    /** How many of [bars] belong to the words [lyrics] sung on them: whole fours, till they are sung out; all, unless four more at least are left. */
    private fun sungBars(layout: ChordChartLayout, bars: List<Int>, lyrics: List<Int>): Int {
        val until = sungUntil(layout.lyrics[lyrics.last()], layout.bars[bars.last()].endMs)
        val sung = bars.count { layout.bars[it].startMs < until }
        val kept = ((sung + 3) / 4 * 4).coerceAtLeast(4)
        return if (bars.size - kept >= 4) kept else bars.size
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
            // What is played on long after the words is music without words of its own
            val bars = row.bars.toList()
            val sung = if (row.lyrics.isEmpty()) bars.size else sungBars(layout, bars, row.lyrics)
            val line = line(layout, row.section, bars.take(sung), row.lyrics)
            lines += if (above) split(layout, line) else listOf(line)
            if (sung < bars.size) lines += line(layout, row.section, bars.drop(sung), emptyList())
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
        // Words timed past the music's end (or before it) are still within their line
        fun at(ms: Long) = ms.coerceIn(line.startMs, maxOf(line.startMs, line.endMs))
        val of = line.chords.groupBy { c -> starts.indexOfLast { it <= c.ms + SLACK_MS }.coerceAtLeast(0) }
        return line.lyrics.mapIndexed { i, lyric ->
            SongbookLine(line.section, line.bars, listOf(lyric), of[i].orEmpty(),
                if (i == 0) line.startMs else at(starts[i]), if (i + 1 < starts.size) at(starts[i + 1]) else line.endMs)
        }
    }
}
