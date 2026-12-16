package com.lumenchord.pianoweave.sheet

/**
 * Chord symbols as written on the chart: the server's spelling in the song's key, or, moved [semitones], every root
 * and bass spelled again by its pitch class in the new key (sharps in a key of sharps, flats in a key of flats), as
 * [SheetTranspose] moves the sheet's key. [simple] writes a beginner's chart: the simple quality, no slash bass.
 */
object ChordSymbols {
    private val SHARPS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLATS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    /** Pitch class [pc] in a key of [fifths]; with no sharps or one, the flats borrowed there are written as everyone does (B♭ in C, not A♯). */
    fun pitchName(pc: Int, fifths: Int): String = Math.floorMod(pc, 12).let { if (fifths < 0 || fifths < 2 && (it == 3 || it == 10)) FLATS[it] else SHARPS[it] }

    /** [key] moved [semitones]: its signature moved as the sheet's, its tonic spelled in it. */
    fun key(key: ChartKey, semitones: Int): ChartKey {
        if (Math.floorMod(semitones, 12) == 0) return key
        val fifths = SheetTranspose.fifths(key.fifths, semitones)
        val pc = Math.floorMod(key.pc + semitones, 12)
        return ChartKey(pitchName(pc, fifths), pc, key.isMinor, fifths)
    }

    /** A chord symbol's parts, to set its quality smaller and raised as printed chord sheets do: `F#` `m7` `/C#`. */
    data class Parts(val root: String, val quality: String, val bass: String?) {
        override fun toString() = root + quality + (bass?.let { "/$it" } ?: "")
    }

    /** [chord], written in a key of [fifths] (the song's or its section's, before moving). */
    fun parts(chord: ChartChord, simple: Boolean, semitones: Int, fifths: Int): Parts {
        val moved = Math.floorMod(semitones, 12) != 0
        val newFifths = if (moved) SheetTranspose.fifths(fifths, semitones) else fifths
        val root = if (moved) pitchName(chord.rootPc + semitones, newFifths) else chord.root
        val quality = if (simple) chord.simple else chord.quality
        val bass = when {
            simple || chord.bassPc == null -> null
            moved -> pitchName(chord.bassPc + semitones, newFifths)
            else -> chord.bass
        }
        return Parts(root, quality, bass)
    }

    fun symbol(chord: ChartChord, simple: Boolean, semitones: Int, fifths: Int): String = parts(chord, simple, semitones, fifths).toString()
}

/**
 * A chart laid out for reading: its bars, each a cell per beat, grouped into its [sections] (the user's, when they made
 * their own, else the chart's); or, not metered, its chords in lines, as a chord sheet writes them, grouped likewise.
 * Plain code, so `ChordChartLayoutTest` checks it on the JVM; the view and the PDF both draw it.
 */
class ChordChartLayout(
    val score: SheetScore,
    val chart: ChordChart,
    val sections: List<ChartSection> = chart.sections,
    /** The song's lyrics as shown (in order of time), for the lines a chord sheet with words writes ([lyricRows]). */
    val lyrics: List<LyricLine> = emptyList()
) {

    /**
     * A bar: [cells] one per beat of its [meter] as a player counts them ([Meters]: 6/8 has two), each a chord index,
     * [NO_CHORD], or [HOLD] (a dot: no change), and one more for a chord that changes between two beats ([onBeat] says
     * which); [changed] where a change of the chart stands (beat 1 names what sounds even without one). It starts at
     * grid step [start] and is [length] long; cell k starts [starts] k steps into it, where an edit of it is anchored.
     */
    class Bar(
        val index: Int,
        val number: Int,
        val cells: IntArray,
        val startMs: Long,
        val endMs: Long,
        val start: Int,
        val length: Int,
        val starts: IntArray,
        val onBeat: BooleanArray,
        val changed: BooleanArray,
        val meter: Pair<Int, Int>,
        /** Whether the bar says its metre: where it changes, in a song where it does. */
        val showsMeter: Boolean = false
    ) {
        /** The grid step of cell [k]. */
        fun stepOf(k: Int): Int = start + starts[k]

        /** How far into the bar cell [k] starts, of 1. */
        fun part(k: Int): Float = starts[k].toFloat() / length.coerceAtLeast(1)

        /** The song time cell [k] starts. */
        fun msOf(k: Int): Long = startMs + (endMs - startMs) * starts[k] / length.coerceAtLeast(1)

        /** The cell playing at [ms] (the first before the bar, the last after it). */
        fun cellAt(ms: Long): Int = cells.indices.lastOrNull { msOf(it) <= ms } ?: 0

        /** The beat cell [k] is in, counted from 1. */
        fun beatNumber(k: Int): Int = (0..k.coerceIn(cells.indices)).count { onBeat[it] }.coerceAtLeast(1)

        /** How many beats the bar has. */
        val beats: Int get() = onBeat.count { it }
    }

    /** Whether a section comes back, or is played several times in a row: what writing repeats short changes. */
    val hasRepeats: Boolean get() = sections.any { it.repeatOf != null || it.times > 1 }

    /** A beat of a bar (one of its [Bar.cells]), as the editor selects it. */
    data class Cell(val bar: Int, val beat: Int)

    /** The beat [beats] after (or before, negative) [cell], across bars; null past either end. */
    fun cellAfter(cell: Cell, beats: Int): Cell? {
        var bar = cell.bar
        var beat = cell.beat + beats
        while (bar in bars.indices && beat >= bars[bar].cells.size) { beat -= bars[bar].cells.size; bar++ }
        while (bar in bars.indices && beat < 0) { bar--; if (bar >= 0) beat += bars[bar].cells.size }
        return if (bar in bars.indices && beat in bars[bar].cells.indices) Cell(bar, beat) else null
    }

    /** The chord sounding at [cell] (an index of the chart's chords), or [NO_CHORD]. */
    fun chordAt(cell: Cell): Int {
        val cells = bars.getOrNull(cell.bar)?.cells ?: return NO_CHORD
        for (k in cell.beat.coerceIn(0, cells.size - 1) downTo 0) if (cells[k] != HOLD) return cells[k]
        return NO_CHORD
    }

    /** The section bar [bar] is in (an index of [sections]), or -1. */
    fun sectionOf(bar: Int): Int = sectionOfBar.getOrElse(bar) { -1 }

    /**
     * Bars [bars] under section [section] (an index of [sections]), or none for bars outside every section. A section
     * played several times in a row ([ChartSection.times]) shows one pass, [allBars] being every pass.
     */
    class Block(val section: Int?, val bars: IntRange, val allBars: IntRange = bars)

    /** Not metered: chord lines (indices of [ChordChart.changes] that name a chord) under section [section], or none. */
    class LineBlock(val section: Int?, val lines: List<List<Int>>)

    val bars: List<Bar> = if (chart.metered) makeBars() else emptyList()
    val blocks: List<Block> = if (chart.metered) makeBlocks() else emptyList()
    val lineBlocks: List<LineBlock> = if (chart.metered) emptyList() else makeLines()

    /**
     * A line of a chart with bars as a chord sheet with words writes it: bars [bars] (all in one section, or in none:
     * [section]), and the lyric lines (indices of [lyrics]) that start on it, their words before its bars.
     */
    class LyricRow(val section: Int?, val bars: IntRange, val lyrics: List<Int>) {
        val first get() = bars.first
    }

    /**
     * The chart's lines by its lyrics, as the server writes them: a line starts at the bar line nearest a lyric line's
     * start (so a pickup sung just before the bar belongs to it), at every section's start and end, and at the first
     * bar; a lyric line that starts within a bar of the one that began a line joins it (captions split lines
     * anywhere); a line without words longer than [WORDLESS_LINE_MAX] bars is cut in lines of [WORDLESS_LINE] bars.
     */
    val lyricRows: List<LyricRow> by lazy { if (chart.metered && bars.isNotEmpty()) makeLyricRows() else emptyList() }

    /** Not metered: the lyric lines (indices of [lyrics]) of each chord line, by the line's first change: those starting from it to the next line. */
    val lineLyrics: Map<Int, List<Int>> by lazy { if (chart.metered) emptyMap() else makeLineLyrics() }

    /** The bar line nearest [ms]: the start of the bar playing, or of the next once past the middle of it. */
    fun nearestBarLine(ms: Long): Int {
        val b = barAt(ms).coerceIn(0, bars.size - 1)
        val bar = bars[b]
        return if (ms - bar.startMs > (bar.endMs - bar.startMs) / 2 && b + 1 < bars.size) b + 1 else b
    }

    private fun makeLyricRows(): List<LyricRow> {
        val bounds = sortedSetOf(0, bars.size)
        val sectionBounds = HashSet<Int>()
        for (s in sections) {
            if (s.start < bars.size) { bounds += s.start; sectionBounds += s.start }
            if (s.end < bars.size) { bounds += s.end; sectionBounds += s.end }
        }
        val words = HashMap<Int, MutableList<Int>>()
        var lastBar = -1
        for ((i, line) in lyrics.withIndex()) {
            val b = nearestBarLine(line.startMs)
            if (lastBar >= 0 && b - lastBar < 2 && sectionBounds.none { it in lastBar + 1..b }) {
                words.getValue(lastBar) += i
            } else {
                bounds += b
                words.getOrPut(b) { ArrayList() } += i
                lastBar = b
            }
        }
        val rows = ArrayList<LyricRow>()
        for ((start, end) in bounds.toList().zipWithNext()) {
            if (end <= start) continue
            val section = sectionOfBar.getOrNull(start)?.takeIf { it >= 0 }
            val lyric = words[start].orEmpty()
            if (lyric.isEmpty() && end - start > WORDLESS_LINE_MAX) {
                (start until end).chunked(WORDLESS_LINE).forEach { rows += LyricRow(section, it.first()..it.last(), emptyList()) }
            } else rows += LyricRow(section, start until end, lyric)
        }
        return rows
    }

    private fun makeLineLyrics(): Map<Int, List<Int>> {
        val firsts = lineBlocks.flatMap { b -> b.lines.map { it.first() } }
        if (firsts.isEmpty()) return emptyMap()
        val out = HashMap<Int, MutableList<Int>>()
        for ((i, line) in lyrics.withIndex()) {
            // The last line starting at or before it (the first line takes any before it)
            var at = firsts.first()
            for (f in firsts) if (chart.changes[f].ms <= line.startMs + LINE_SLACK_MS) at = f else break
            out.getOrPut(at) { ArrayList() } += i
        }
        return out
    }

    /** The units of [sections]: the number of bars, or of chord changes in a chart without bars. */
    val unitTotal: Int get() = if (chart.unitIsBars) score.measures.size else chart.changes.size

    private val sectionOfBar: IntArray = IntArray(score.measures.size) { -1 }.also { of ->
        if (chart.unitIsBars) sections.forEachIndexed { i, s -> for (b in s.start until minOf(s.end, of.size)) of[b] = i }
    }

    /** The key signature bar [measure]'s chords are spelled in: its section's own key, else the song's. */
    fun fifthsAt(measure: Int): Int =
        sectionOfBar.getOrNull(measure)?.takeIf { it >= 0 }?.let { sections[it].key?.fifths } ?: chart.key.fifths

    /**
     * Where words sung from [ms] stand on a line of [bars]: the bar (its place in [bars]) and the beat nearest; the
     * first beat for words sung before the line (a pickup), the last for words after it.
     */
    fun wordsPlace(bars: List<Int>, ms: Long): Pair<Int, Int> {
        val i = bars.indexOfLast { this.bars[it].startMs <= ms }
        if (i < 0) return 0 to 0
        val bar = this.bars[bars[i]]
        val beat = bar.cells.indices.minByOrNull { kotlin.math.abs(bar.msOf(it) - ms) } ?: 0
        return if (i + 1 < bars.size && bar.endMs - ms < kotlin.math.abs(bar.msOf(beat) - ms)) i + 1 to 0 else i to beat
    }

    /** The bar playing at [ms] of the song. */
    fun barAt(ms: Long): Int = score.measureAt(score.positionAt(ms))

    /**
     * The bar to light for bar [bar] playing: itself, or, in a section whose repeats are folded into one pass, the
     * same bar of the pass shown.
     */
    fun shownBar(bar: Int, folded: Boolean): Int {
        val section = sectionOfBar.getOrNull(bar)?.takeIf { it >= 0 }?.let { sections[it] } ?: return bar
        if (!folded || section.times <= 1 || section.passLength == section.end - section.start) return bar
        return section.start + (bar - section.start) % section.passLength
    }

    /** Not metered: the change sounding at [ms] (an index of [ChordChart.changes]), or -1 (before the first, or no chord). */
    fun changeAt(ms: Long): Int {
        val changes = chart.changes
        var low = 0
        var high = changes.size - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (changes[mid].ms <= ms) { found = mid; low = mid + 1 } else high = mid - 1
        }
        return if (found < 0 || changes[found].chord == null) -1 else found
    }

    /** The chord at [cell] written out: its symbol, the no-chord mark, or a dot. */
    fun cellText(cell: Int, measure: Int, simple: Boolean, semitones: Int, noChord: String): String = when (cell) {
        HOLD -> DOT
        NO_CHORD -> noChord
        else -> ChordSymbols.symbol(chart.chords[cell], simple, semitones, fifthsAt(measure))
    }

    /** The chord at [cell] in parts, or null for a dot or no chord. */
    fun cellParts(cell: Int, measure: Int, simple: Boolean, semitones: Int): ChordSymbols.Parts? =
        if (cell < 0) null else ChordSymbols.parts(chart.chords[cell], simple, semitones, fifthsAt(measure))

    /** Bar [bar] as a chord sheet writes it: `| D . . F#m7 |`. */
    fun barText(bar: Bar, simple: Boolean, semitones: Int, noChord: String): String =
        bar.cells.joinToString(" ", prefix = "| ", postfix = " |") { cellText(it, bar.index, simple, semitones, noChord) }

    /**
     * This chart as it is read with [simple] names or full ones: changes to a chord written the same as the one before
     * are no changes (but for the first of a line or section without bars). Edits are made on the chart itself.
     */
    fun merged(simple: Boolean): ChordChartLayout {
        fun name(c: ChartChord) = if (simple) listOf(c.root, c.simple) else listOf(c.root, c.quality, c.bass)
        val firsts = HashMap<List<String?>, Int>()
        val same = chart.chords.mapIndexed { i, c -> firsts.getOrPut(name(c)) { i } }
        val changes = chart.changes
        val starts = HashSet<Int>()
        for (l in chart.lines) starts += l.first
        if (!chart.unitIsBars) for (s in sections) { starts += s.start; starts += s.end }
        val kept = ArrayList<ChartChange>()
        /** Where each change is now: the number kept before it. */
        val place = IntArray(changes.size + 1)
        for ((i, c) in changes.withIndex()) {
            place[i] = kept.size
            val chord = c.chord?.let { same[it] }
            if (kept.isEmpty() || i in starts || kept.last().chord != chord) kept += c.copy(chord = chord)
        }
        place[changes.size] = kept.size
        if (kept.size == changes.size) return this
        fun at(i: Int) = place[i.coerceIn(0, changes.size)]
        fun moved(s: ChartSection) = if (chart.unitIsBars) s else s.copy(start = at(s.start), end = at(s.end))
        return ChordChartLayout(score, ChordChart(chart.metered, chart.key, chart.relative, chart.tempo, chart.meter, chart.chords, kept,
            chart.sections.map(::moved), chart.unitIsBars, chart.lines.map { at(it.first) until at(it.last + 1) }), sections.map(::moved), lyrics)
    }

    private fun makeBars(): List<Bar> {
        val measures = score.measures
        val changes = chart.changes
        var meter = chart.meter ?: (4 to 4)
        // The first bar's own meter, if it has one, wins over the song's most common
        measures.firstOrNull()?.time?.let { meter = it }
        val meters = measures.map { m -> m.time?.let { meter = it }; meter }
        fun unitOf(meter: Pair<Int, Int>) = (score.divisions * 4 / meter.second).coerceAtLeast(1)
        // The changes of each bar, and from them how an odd metre is counted
        var next = 0
        val ofBar = measures.map { m ->
            val from = next
            while (next < changes.size && changes[next].start < m.start + m.length) next++
            changes.subList(from, next)
        }
        val groups = meters.distinct().associateWith { of ->
            Meters.grouping(of, measures.indices.filter { meters[it] == of }.flatMap { i -> ofBar[i].map { ((it.start - measures[i].start).coerceAtLeast(0)) / unitOf(of) } })
        }
        // A metre is said where it changes, and after a section that is (or may be) written short
        val isMixed = meters.distinct().size > 1
        val afterRepeat = if (!chart.unitIsBars) emptySet() else sections.zipWithNext().filter { (a, _) -> a.repeatOf != null || a.times > 1 }.map { it.second.start }.toSet()
        var sounding = NO_CHORD
        return measures.mapIndexed { index, m ->
            val unit = unitOf(meters[index])
            val beats = Meters.starts(groups.getValue(meters[index])).map { it * unit }.filter { it == 0 || it < m.length }
            // On its beat, or, changing between two, at a place of its own
            val at = ofBar[index].map { c -> (c.start - m.start).coerceIn(0, maxOf(0, m.length - 1)).let { it - it % unit } }
            val starts = (beats + at).distinct().sorted().take(MAX_BEATS)
            val cells = IntArray(starts.size) { HOLD }
            val changed = BooleanArray(starts.size)
            val atStart = sounding
            for ((i, change) in ofBar[index].withIndex()) {
                val k = starts.indexOfLast { it <= at[i] }
                cells[k] = change.chord ?: NO_CHORD
                changed[k] = true
                sounding = cells[k]
            }
            // Every bar names what sounds at its start, so a bar is read on its own
            if (cells[0] == HOLD) cells[0] = atStart
            Bar(index, m.number, cells, m.timeMs, measures.getOrNull(index + 1)?.timeMs ?: score.endMs, m.start, m.length, starts.toIntArray(),
                BooleanArray(starts.size) { starts[it] in beats }, changed, meters[index],
                showsMeter = isMixed && (index == 0 || meters[index - 1] != meters[index] || index in afterRepeat))
        }
    }

    private fun makeBlocks(): List<Block> {
        val blocks = ArrayList<Block>()
        var at = 0
        for ((i, s) in sections.withIndex()) {
            if (s.start >= bars.size) break
            if (s.start > at) blocks += Block(null, at until s.start)
            val end = minOf(s.end, bars.size)
            blocks += Block(i, s.start until minOf(s.start + s.passLength, end), s.start until end)
            at = end
        }
        if (at < bars.size) blocks += Block(null, at until bars.size)
        return blocks
    }

    /** The server's lines, or, from a server before them, the chords four to a line; under the sections over changes. */
    private fun makeLines(): List<LineBlock> {
        val changes = chart.changes
        val lines = if (chart.lines.isNotEmpty()) chart.lines.map { range -> range.filter { changes[it].chord != null } }.filter { it.isNotEmpty() }
            else changes.indices.filter { changes[it].chord != null }.chunked(LINE_CHORDS)
        if (sections.isEmpty() || chart.unitIsBars) return listOf(LineBlock(null, lines))
        val sectionOf = IntArray(changes.size) { -1 }
        sections.forEachIndexed { i, s -> for (c in s.start until minOf(s.end, changes.size)) sectionOf[c] = i }
        // A line that a section starts within is cut there: each section's chords under its own name
        val cut = lines.flatMap { line ->
            val pieces = ArrayList<List<Int>>()
            var piece = ArrayList<Int>()
            for (c in line) {
                if (piece.isNotEmpty() && sectionOf[c] != sectionOf[piece.last()]) { pieces += piece; piece = ArrayList() }
                piece += c
            }
            pieces += piece
            pieces
        }
        val blocks = ArrayList<LineBlock>()
        for (line in cut) {
            val section = sectionOf[line.first()].takeIf { it >= 0 }
            if (blocks.lastOrNull()?.section == section && blocks.isNotEmpty()) {
                blocks[blocks.size - 1] = LineBlock(section, blocks.last().lines + listOf(line))
            } else blocks += LineBlock(section, listOf(line))
        }
        return blocks
    }

    companion object {
        /**
         * The chart as the user sees it: [chart] of [score] with the user's own sections ([layout]) and chord edits
         * ([edits]) applied, and whether either had to be fitted to it (a chart made again since they were made).
         */
        fun shown(
            score: SheetScore,
            chart: ChordChart,
            layout: SectionLayout?,
            edits: ChordEdits?,
            lyrics: List<LyricLine> = emptyList()
        ): Pair<ChordChartLayout, Boolean> {
            val units = if (chart.unitIsBars) score.measures.size else chart.changes.size
            val (sections, cut) = SectionLayout.sectionsFor(chart, units, layout)
            val applied = edits?.apply(chart, score, sections) ?: return ChordChartLayout(score, chart, sections, lyrics) to cut
            return ChordChartLayout(score, applied.chart, applied.sections, lyrics) to (cut || applied.moved)
        }

        /** A line without words longer than this many bars is cut in lines of [WORDLESS_LINE]. */
        const val WORDLESS_LINE_MAX = 8
        const val WORDLESS_LINE = 4
        /** Without bars, a lyric line this close before a chord line's first change still belongs to it. */
        private const val LINE_SLACK_MS = 250L

        const val HOLD = -2
        const val NO_CHORD = -1
        const val DOT = "."
        private const val MAX_BEATS = 16
        /** Chords to a line, by time, when the server sent no lines: as a chord sheet writes them. */
        const val LINE_CHORDS = 4

        /** "m:ss" (or "h:mm:ss") of [ms]. */
        fun clock(ms: Long): String {
            val total = ms / 1000
            val h = total / 3600
            val m = total / 60 % 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}
