package com.lumenchord.pianoweave.sheet

/**
 * Chord symbols as written on the chart: the server's spelling in the song's key, or, moved [semitones], every root
 * and bass spelled again by its pitch class in the new key (sharps in a key of sharps, flats in a key of flats), as
 * [SheetTranspose] moves the sheet's key. [simple] writes a beginner's chart: the simple quality, no slash bass.
 */
object ChordSymbols {
    private val SHARPS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLATS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    /** Pitch class [pc] in a key of [fifths]. */
    fun pitchName(pc: Int, fifths: Int): String = (if (fifths >= 0) SHARPS else FLATS)[Math.floorMod(pc, 12)]

    /** [key] moved [semitones]: its signature moved as the sheet's, its tonic spelled in it. */
    fun key(key: ChartKey, semitones: Int): ChartKey {
        if (Math.floorMod(semitones, 12) == 0) return key
        val fifths = SheetTranspose.fifths(key.fifths, semitones)
        val pc = Math.floorMod(key.pc + semitones, 12)
        return ChartKey(pitchName(pc, fifths), pc, key.isMinor, fifths)
    }

    /** [chord], written in a key of [fifths] (the song's or its section's, before moving). */
    fun symbol(chord: ChartChord, simple: Boolean, semitones: Int, fifths: Int): String {
        val moved = Math.floorMod(semitones, 12) != 0
        val newFifths = if (moved) SheetTranspose.fifths(fifths, semitones) else fifths
        val root = if (moved) pitchName(chord.rootPc + semitones, newFifths) else chord.root
        val quality = if (simple) chord.simple else chord.quality
        val bass = when {
            simple || chord.bassPc == null -> null
            moved -> pitchName(chord.bassPc + semitones, newFifths)
            else -> chord.bass
        }
        return root + quality + (bass?.let { "/$it" } ?: "")
    }
}

/**
 * A chart laid out for reading: its bars, each a cell per beat, grouped into its sections; or, not metered, its
 * chords by time. Plain code, so `ChordChartLayoutTest` checks it on the JVM; the view and the PDF both draw it.
 */
class ChordChartLayout(val score: SheetScore, val chart: ChordChart) {

    /** A bar: [cells] one per beat, each a chord index, [NO_CHORD], or [HOLD] (a dot: no change). */
    class Bar(val index: Int, val number: Int, val cells: IntArray, val startMs: Long, val endMs: Long)

    /** Bars [bars] under section [section] (an index of [ChordChart.sections]), or none for bars outside every section. */
    class Block(val section: Int?, val bars: IntRange)

    val bars: List<Bar> = if (chart.metered) makeBars() else emptyList()
    val blocks: List<Block> = if (chart.metered) makeBlocks() else emptyList()

    /** Not metered: each change to a chord, in time (a change to no chord only ends the one before). */
    val timeline: List<ChartChange>
    /** For each of the chart's changes, the [timeline] entry sounding from it, or -1 (no chord). */
    private val sounding: IntArray

    init {
        val kept = ArrayList<ChartChange>()
        val of = IntArray(chart.changes.size) { -1 }
        if (!chart.metered) {
            var previous: Int? = null
            for ((i, change) in chart.changes.withIndex()) {
                if (change.chord != null && change.chord != previous) kept += change
                if (change.chord != null) of[i] = kept.size - 1
                previous = change.chord
            }
        }
        timeline = kept
        sounding = of
    }

    private val sectionOfBar: IntArray = IntArray(score.measures.size) { -1 }.also { of ->
        chart.sections.forEachIndexed { i, s -> for (b in s.start until minOf(s.end, of.size)) of[b] = i }
    }

    /** The key signature bar [measure]'s chords are spelled in: its section's own key, else the song's. */
    fun fifthsAt(measure: Int): Int =
        sectionOfBar.getOrNull(measure)?.takeIf { it >= 0 }?.let { chart.sections[it].key?.fifths } ?: chart.key.fifths

    /** The bar playing at [ms] of the song. */
    fun barAt(ms: Long): Int = score.measureAt(score.positionAt(ms))

    /** Not metered: the index in [timeline] of the chord sounding at [ms], or -1 (before the first, or no chord). */
    fun timelineAt(ms: Long): Int {
        val changes = chart.changes
        var low = 0
        var high = changes.size - 1
        var found = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (changes[mid].ms <= ms) { found = mid; low = mid + 1 } else high = mid - 1
        }
        return if (found < 0) -1 else sounding[found]
    }

    /** The chord at [cell] written out: its symbol, the no-chord mark, or a dot. */
    fun cellText(cell: Int, measure: Int, simple: Boolean, semitones: Int, noChord: String): String = when (cell) {
        HOLD -> DOT
        NO_CHORD -> noChord
        else -> ChordSymbols.symbol(chart.chords[cell], simple, semitones, fifthsAt(measure))
    }

    /** Bar [bar] as a chord sheet writes it: `| D . . F#m7 |`. */
    fun barText(bar: Bar, simple: Boolean, semitones: Int, noChord: String): String =
        bar.cells.joinToString(" ", prefix = "| ", postfix = " |") { cellText(it, bar.index, simple, semitones, noChord) }

    private fun makeBars(): List<Bar> {
        val measures = score.measures
        val changes = chart.changes
        var meter = chart.meter ?: (4 to 4)
        // The first bar's own meter, if it has one, wins over the song's most common
        measures.firstOrNull()?.time?.let { meter = it }
        var next = 0
        var sounding = NO_CHORD
        return measures.mapIndexed { index, m ->
            m.time?.let { meter = it }
            val beat = (score.divisions * 4 / meter.second).coerceAtLeast(1)
            val count = ((m.length + beat - 1) / beat).coerceIn(1, MAX_BEATS)
            val cells = IntArray(count) { HOLD }
            val atStart = sounding
            while (next < changes.size && changes[next].start < m.start + m.length) {
                val change = changes[next++]
                val at = ((change.start - m.start).coerceAtLeast(0) / beat).coerceIn(0, count - 1)
                cells[at] = change.chord ?: NO_CHORD
                sounding = cells[at]
            }
            // Every bar names what sounds at its start, so a bar is read on its own
            if (cells[0] == HOLD) cells[0] = atStart
            Bar(index, m.number, cells, m.timeMs, measures.getOrNull(index + 1)?.timeMs ?: score.endMs)
        }
    }

    private fun makeBlocks(): List<Block> {
        val blocks = ArrayList<Block>()
        var at = 0
        for ((i, s) in chart.sections.withIndex()) {
            if (s.start >= bars.size) break
            if (s.start > at) blocks += Block(null, at until s.start)
            blocks += Block(i, s.start until minOf(s.end, bars.size))
            at = minOf(s.end, bars.size)
        }
        if (at < bars.size) blocks += Block(null, at until bars.size)
        return blocks
    }

    companion object {
        const val HOLD = -2
        const val NO_CHORD = -1
        const val DOT = "."
        private const val MAX_BEATS = 16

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
