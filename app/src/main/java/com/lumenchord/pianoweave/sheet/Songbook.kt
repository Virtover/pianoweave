package com.lumenchord.pianoweave.sheet

/**
 * The chord chart as a songbook writes it, in plain code (`SongbookTest` checks it on the JVM; the chord view and the
 * PDF draw by it). Two styles ([ChordPosition]):
 *
 * - Beside the lyrics: each line's words, then its bars `| D · · F#m7 |`, a chord or a dot a beat ([tokens]), all in
 *   one column of equal slots the whole song through ([Slots]), so every bar line stands under another.
 * - Above the syllables: each chord over the word (or the part of it) where it changes ([pieces]), placed by time.
 *
 * Music without words is neither: with a steady tempo, equal bars across the whole width, every chord on its beat's
 * column ([evenBar], [evenPerLine]); without one, its chords four to a line in columns ([fourColumns]).
 */
object Songbook {

    /** Where a bar's beat stands in its cell: a chord (or "no chord", [value] [ChordChartLayout.NO_CHORD]) or a dot. */
    sealed interface Token {
        /** The beat. */
        val beat: Int
    }

    data class Chord(override val beat: Int, val value: Int) : Token
    data class Dot(override val beat: Int) : Token

    /**
     * A bar's tokens: a chord held the whole bar is the chord alone; otherwise every beat, a dot where one holds
     * ([everyBeat]: always every beat, for a bar whose beat is being edited).
     */
    fun tokens(cells: IntArray, everyBeat: Boolean = false): List<Token> {
        if (cells.isEmpty()) return emptyList()
        if (!everyBeat && cells[0] != ChordChartLayout.HOLD && (1 until cells.size).all { cells[it] == ChordChartLayout.HOLD }) return listOf(Chord(0, cells[0]))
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

    /**
     * The column a song's bars stand in: [count] slots, each [width] wide. A normal bar takes one, a wider one as many
     * whole ones as it needs, so every bar line of the song falls on a slot's edge.
     */
    class Slots(val width: Float, val count: Int) {
        val room: Float get() = width * count
        fun span(bar: Float): Int = kotlin.math.ceil((bar - 0.5f) / width).toInt().coerceIn(1, count)

        /**
         * A line's bars ([bars], their widths) as the rows it takes: as many bars to each as it has slots for; bars of
         * one slot each in twos or fours rather than three and one, as phrases go, where that takes no more than a row more.
         */
        fun rows(bars: List<Float>): List<IntRange> {
            if (bars.all { span(it) == 1 } && bars.size > count) {
                val phrase = if (count >= 4) count / 4 * 4 else if (count == 3) 2 else count
                fun rows(n: Int) = (bars.size + n - 1) / n
                val even = bars.size % count != 0 && (rows(phrase) == rows(count) || bars.size % phrase == 0 && rows(phrase) == rows(count) + 1)
                val n = if (even) phrase else count
                return (bars.indices step n).map { it until minOf(it + n, bars.size) }
            }
            val out = ArrayList<IntRange>()
            var from = 0
            var used = 0
            for ((i, w) in bars.withIndex()) {
                val span = span(w)
                if (i > from && used + span > count) { out += from until i; from = i; used = 0 }
                used += span
            }
            if (bars.isNotEmpty()) out += from until bars.size
            return out
        }
    }

    /**
     * The slots for a song of [lines] (their bars' widths) in [room] at most, which no bar is wider than: at least half
     * of its bars take one slot each; then the fewest rows, and the narrowest column,
     * which leaves the words more.
     */
    fun slots(lines: List<List<Float>>, room: Float): Slots {
        val widths = lines.flatten().sorted()
        if (widths.isEmpty()) return Slots(room, 1)
        val widest = widths.last()
        return widths.drop(widths.size / 2).distinctBy { it.toInt() }.map { w ->
            val count = (room / w).toInt().coerceIn(1, 16)
            Slots(maxOf(w, widest / count), count)
        }.minWith(compareBy<Slots>({ s -> lines.sumOf { s.rows(it).size } }, { s -> slotsUsed(s, lines) * s.width }, { s -> widths.count { s.span(it) > 1 } }))
    }

    /** The most slots any row of [lines] takes: the rest of the column is the words'. */
    fun slotsUsed(slots: Slots, lines: List<List<Float>>): Int =
        lines.maxOfOrNull { bars -> slots.rows(bars).maxOfOrNull { r -> r.sumOf { slots.span(bars[it]) } } ?: 0 }?.coerceAtLeast(1) ?: 1

    /** A bar of the even grid: each beat's left edge ([xs]: a chord's, or a dot's centre), [shown] where it has room, and where its last chord ends. */
    class EvenBar(val xs: FloatArray, val shown: BooleanArray, val end: Float)

    /**
     * A bar [width] wide of [tokens], one a beat, each on its beat's column after [lead]. What follows a chord is at
     * least [clear] after it: a chord moves right within its bar for that, a dot too, or it is left out where that
     * would take it to the next beat.
     */
    fun evenBar(tokens: List<Token>, chordWidth: (Int) -> Float, width: Float, lead: Float, clear: Float): EvenBar {
        val beat = (width - lead) / tokens.size.coerceAtLeast(1)
        val xs = FloatArray(tokens.size)
        val shown = BooleanArray(tokens.size) { true }
        var end = -clear
        for ((i, t) in tokens.withIndex()) {
            val column = lead + i * beat
            xs[i] = maxOf(column, end + clear)
            if (t is Chord) end = xs[i] + chordWidth(i)
            else shown[i] = xs[i] < column + beat * 0.7f
        }
        return EvenBar(xs, shown, maxOf(end, 0f))
    }

    /** How many equal bars a line of a whole song takes: four where [fits] (the bars' width for that many), else two, else one. */
    fun evenPerLine(fits: (Int) -> Boolean): Int = if (fits(4)) 4 else if (fits(2)) 2 else 1

    /** Chords [widths] wide in four columns of [room], a wide one moving those after it right by [clear], or to the next row. */
    fun fourColumns(widths: List<Float>, room: Float, clear: Float): Flow {
        val row = IntArray(widths.size)
        val x = FloatArray(widths.size)
        var line = 0
        var column = 0
        var end = -clear
        for ((i, w) in widths.withIndex()) {
            x[i] = maxOf(room / 4 * column, end + clear)
            if (column == 4 || column > 0 && x[i] + w > room) { line++; column = 0; x[i] = 0f }
            row[i] = line
            end = x[i] + w
            column++
        }
        return Flow(row, x, if (widths.isEmpty()) 0 else line + 1)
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

    /** Where each piece of a line stands: its row of the wrapped line ([row], of [rows]) and its left edge ([x]). */
    class Flow(val row: IntArray, val x: FloatArray, val rows: Int)

    /**
     * The [pieces] of a line set one after another within [room]: each as wide as its words or, where its chord is
     * wider, as the chord and [pad] after it, so chords never meet; wrapped between words, a word never broken.
     */
    fun flow(pieces: List<Piece>, textWidth: (Int) -> Float, chordWidth: (Int) -> Float, pad: Float, room: Float): Flow {
        val row = IntArray(pieces.size)
        val x = FloatArray(pieces.size)
        var line = 0
        var at = 0f
        var i = 0
        while (i < pieces.size) {
            // A word: its pieces up to the one that ends with a space (a chord after the words stands by itself)
            var end = i
            while (end + 1 < pieces.size && pieces[end].text.isNotEmpty() && !pieces[end].text.endsWith(' ') && pieces[end + 1].text.isNotEmpty()) end++
            val widths = (i..end).map { k -> maxOf(textWidth(k), if (pieces[k].chord != null) chordWidth(k) + pad else 0f) }
            // What must fit: the last piece without the pad after its chord
            val needed = widths.dropLast(1).sum() + maxOf(textWidth(end), if (pieces[end].chord != null) chordWidth(end) else 0f)
            if (at > 0f && at + needed > room) { line++; at = 0f }
            for (k in i..end) {
                row[k] = line
                x[k] = at
                at += widths[k - i]
            }
            i = end + 1
        }
        return Flow(row, x, if (pieces.isEmpty()) 0 else line + 1)
    }

    /** [flow], its rows about as long as each other where it takes more than one: no word is left alone on the last. */
    fun balancedFlow(pieces: List<Piece>, textWidth: (Int) -> Float, chordWidth: (Int) -> Float, pad: Float, room: Float): Flow {
        val full = flow(pieces, textWidth, chordWidth, pad, room)
        if (full.rows < 2) return full
        var best = full
        var low = room / full.rows * 0.5f
        var high = room
        repeat(8) {
            val middle = (low + high) / 2
            val set = flow(pieces, textWidth, chordWidth, pad, middle)
            if (set.rows == full.rows) { best = set; high = middle } else low = middle
        }
        return best
    }

    /**
     * Items of heights [heights] in two columns at most [room] high, read down the left one, then the right, then on to
     * the next pair: the end of the left column is a section's start ([headings]) where one is near enough, and never
     * right after one; a last pair that isn't full is shared out evenly. Ranges may be empty.
     */
    fun spreads(heights: List<Float>, headings: Set<Int>, room: Float): List<Pair<IntRange, IntRange>> = spreads(heights, headings) { room }

    /** [spreads] on pages of their own heights: [rooms] of each pair, from 0 (the first has a header). */
    fun spreads(heights: List<Float>, headings: Set<Int>, rooms: (Int) -> Float): List<Pair<IntRange, IntRange>> {
        val out = ArrayList<Pair<IntRange, IntRange>>()
        fun height(from: Int, until: Int): Float { var h = 0f; for (k in from until until) h += heights[k]; return h }
        /** Where a column from [from] ends: full, at a section's start if that leaves it over half full. */
        fun cut(from: Int, room: Float): Int {
            var until = from
            var h = 0f
            while (until < heights.size && (until == from || h + heights[until] <= room)) h += heights[until++]
            if (until >= heights.size) return until
            (until downTo from + 1).firstOrNull { it in headings }?.let { if (height(from, it) >= room * 0.5f) return it }
            while (until - 1 > from && until - 1 in headings) until--
            return until
        }
        var at = 0
        while (at < heights.size) {
            val room = rooms(out.size)
            val total = height(at, heights.size)
            // The rest fits one pair: cut at the section's start nearest its middle, if both sides fit
            if (total <= room * 2) {
                val middle = headings.filter { it > at && height(at, it) <= room && height(it, heights.size) <= room }
                    .minByOrNull { kotlin.math.abs(height(at, it) - total / 2) }
                if (middle != null || total <= room) {
                    val end = middle ?: heights.size
                    out += (at until end) to (end until heights.size)
                    return out
                }
            }
            val left = cut(at, room)
            val right = if (left < heights.size) cut(left, room) else left
            out += (at until left) to (left until right)
            at = right
        }
        return out
    }

    /** Whether two sections are sung to the same words (captions may hear a few differently), or both to none. */
    fun sameWords(a: String, b: String): Boolean {
        fun words(t: String) = t.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        val x = words(a)
        val y = words(b)
        if (x.isEmpty() || y.isEmpty()) return x.isEmpty() && y.isEmpty()
        val left = y.groupingBy { it }.eachCount().toMutableMap()
        val shared = x.count { w -> (left[w] ?: 0).let { n -> if (n > 0) { left[w] = n - 1; true } else false } }
        return shared * 10 >= maxOf(x.size, y.size) * 8
    }
}

/** Where the chart sets its chords: beside each line of lyrics in bars, or above the syllables. */
enum class ChordPosition {
    BESIDE, ABOVE;

    companion object {
        fun fromName(name: String?): ChordPosition = entries.firstOrNull { it.name == name } ?: BESIDE
    }
}
