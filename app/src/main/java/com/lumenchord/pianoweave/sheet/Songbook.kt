package com.lumenchord.pianoweave.sheet

/**
 * The chord chart as a songbook writes it, in plain code (`SongbookTest` checks it on the JVM; the chord view and the
 * PDF draw by it). Two styles ([ChordPosition]):
 *
 * - Beside the lyrics: each line's words, then its bars `| D · · F#m7 |`, a chord or a dot a beat ([tokens]); a
 *   section's bars are as wide as its widest bar in that place ([columns]), so their lines stand one under another,
 *   as many to a line as fit ([barsPerLine]).
 * - Above the syllables: each chord over the word (or the part of it) where it changes ([pieces]), placed by time.
 */
object Songbook {

    /** Where a bar's beat stands in its cell: a chord (or "no chord", [value] [ChordChartLayout.NO_CHORD]) or a dot. */
    sealed interface Token {
        /** The beat. */
        val beat: Int
    }

    data class Chord(override val beat: Int, val value: Int) : Token
    data class Dot(override val beat: Int) : Token

    /** A bar's tokens: a chord held the whole bar is the chord alone; otherwise every beat, a dot where one holds. */
    fun tokens(cells: IntArray): List<Token> {
        if (cells.isEmpty()) return emptyList()
        if (cells[0] != ChordChartLayout.HOLD && (1 until cells.size).all { cells[it] == ChordChartLayout.HOLD }) return listOf(Chord(0, cells[0]))
        return cells.indices.map { k -> if (cells[k] == ChordChartLayout.HOLD) Dot(k) else Chord(k, cells[k]) }
    }

    /**
     * The left edge of each token in a bar's cell, from its start: [pad] in, a chord [width] wide, a dot [dot] wide,
     * [chordGap] between two chords and [dotGap] between a dot and anything; and the cell's whole width (last).
     */
    fun place(tokens: List<Token>, width: (Chord) -> Float, dot: Float, chordGap: Float, dotGap: Float, pad: Float): Pair<FloatArray, Float> {
        val xs = FloatArray(tokens.size)
        var x = pad
        for ((i, t) in tokens.withIndex()) {
            if (i > 0) x += if (t is Chord && tokens[i - 1] is Chord) chordGap else if (t is Dot && tokens[i - 1] is Dot) 0f else dotGap
            xs[i] = x
            x += if (t is Chord) width(t) else dot
        }
        return xs to (x + pad)
    }

    /** The width each place of a line's bars takes: the widest bar there, of every line of a section ([rows], bars' widths). */
    fun columns(rows: List<List<Float>>, perLine: Int): List<Float> {
        val out = FloatArray(perLine)
        for (row in rows) for ((i, w) in row.withIndex()) out[i % perLine] = maxOf(out[i % perLine], w)
        return out.toList()
    }

    /** The most bars a line of a section takes ([rows], its lines' bars' widths) within [room]; at least one. */
    fun barsPerLine(rows: List<List<Float>>, room: Float): Int {
        val most = rows.maxOfOrNull { it.size } ?: 1
        for (k in most downTo 2) if (columns(rows, k).sum() <= room) return k
        return 1
    }

    /** A piece of a lyric line: its words ([text], a trailing space kept) and the chord ([chord], an index) standing over its start. */
    data class Piece(val chord: Int?, val text: String)

    /**
     * A lyric line sung from [startMs] to [endMs], in pieces with chords changing at [chordMs] (in order) over them: each
     * chord over the start of the word sung nearest its time (by the share of the line sung by then), or within the word
     * where a chord before already has its start, or after the words where they are sung out. Then a piece a word, so a
     * line wraps between words.
     */
    fun pieces(text: String, startMs: Long, endMs: Long, chordMs: List<Long>): List<Piece> {
        val n = text.length
        val wordStarts = text.indices.filter { text[it] != ' ' && (it == 0 || text[it - 1] == ' ') }
        val length = (endMs - startMs).coerceAtLeast(1)
        val at = IntArray(chordMs.size)
        var last = -1
        for ((i, ms) in chordMs.withIndex()) {
            val share = ((ms - startMs).toDouble() / length).coerceIn(0.0, 1.0)
            val wanted = Math.round(share * n).toInt()
            val free = wordStarts.filter { it > last }
            val word = free.minByOrNull { kotlin.math.abs(it - wanted) }
            at[i] = when {
                n == 0 -> 0
                word != null -> word
                last + 1 < n -> maxOf(wanted, last + 1).coerceAtMost(n - 1).let { p -> if (text[p] == ' ') minOf(p + 1, n) else p }
                else -> n
            }
            if (at[i] < n) last = at[i]
        }
        // Cut at each chord, and at each word's start
        val cuts = (listOf(0, n) + at.filter { it < n } + wordStarts).filter { it in 0..n }.toSortedSet().toList()
        val out = ArrayList<Piece>()
        for (i in 0 until cuts.size - 1) out += Piece(null, text.substring(cuts[i], cuts[i + 1]))
        // Each chord on the piece starting where it stands; those after the words, pieces of their own
        val starts = HashMap<Int, Int>()
        var pos = 0
        for ((i, p) in out.withIndex()) {
            starts[pos] = i
            pos += p.text.length
        }
        val result = out.toMutableList()
        for ((i, a) in at.withIndex()) {
            val piece = if (a < n) starts[a] else null
            if (piece != null && result[piece].chord == null) result[piece] = result[piece].copy(chord = i)
            else result += Piece(i, "")
        }
        return result
    }
}

/** Where the chart sets its chords: beside each line of lyrics in bars, or above the syllables. */
enum class ChordPosition {
    BESIDE, ABOVE;

    companion object {
        fun fromName(name: String?): ChordPosition = entries.firstOrNull { it.name == name } ?: BESIDE
    }
}
