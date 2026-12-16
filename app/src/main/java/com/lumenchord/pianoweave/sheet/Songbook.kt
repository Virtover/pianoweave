package com.lumenchord.pianoweave.sheet

/**
 * The chord chart as a songbook writes it, in plain code (`SongbookTest` checks it on the JVM; the chord view and the
 * PDF draw by it). Two styles ([ChordPosition]):
 *
 * - Beside the lyrics: each line's words, then its bars `| D · · F#m7 |`, a chord or a dot a beat ([tokens]), all in
 *   one column of equal bars the whole song through ([Slots]), so every bar line stands under another.
 * - Above the syllables: each chord over the word (or its syllable) where it changes ([words]), placed by time.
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

    /** The column a song's bars stand in: [count] to a row, every one [width] wide. */
    class Slots(val width: Float, val count: Int) {
        val room: Float get() = width * count
        /** The rows [bars] bars of a line take: each filled before the next. */
        fun rows(bars: Int): List<IntRange> = (0 until bars step count).map { it until minOf(it + count, bars) }
    }

    /**
     * The column for a song whose lines have [lines] bars each, within [room]: two bars to a row throughout (four where
     * all fit as they are), or, where one doesn't fit half of it even set [small], one. [natural] and [small] are the
     * bars' widths as usual and as small as they may be set. As narrow as the widest bar lets it be, the words have the rest.
     */
    fun slots(lines: List<Int>, natural: List<Float>, small: List<Float>, room: Float): Slots {
        val longest = lines.maxOrNull() ?: 1
        val widest = natural.maxOrNull() ?: room
        val count = when {
            longest > 2 && widest * 4 <= room -> 4
            longest > 1 && (small.maxOrNull() ?: 0f) * 2 <= room -> 2
            else -> 1
        }
        return Slots(minOf(widest, room / count), minOf(count, longest.coerceAtLeast(1)))
    }

    /** A bar of the even grid: each beat's left edge ([xs]: a chord's, or a dot's centre), [shown] where it has room, and where its last chord ends. */
    class EvenBar(val xs: FloatArray, val shown: BooleanArray, val end: Float)

    /**
     * A bar [width] wide of [tokens], each on its beat's column after [lead] ([part]: how far into the bar it is, of 1). What follows a chord is at
     * least [clear] after it: a chord moves right within its bar for that, a dot too, or it is left out where that
     * would take it to the next beat.
     */
    fun evenBar(tokens: List<Token>, chordWidth: (Int) -> Float, width: Float, lead: Float, clear: Float, part: (Int) -> Float = { it.toFloat() / tokens.size }): EvenBar {
        fun columnOf(i: Int) = lead + (width - lead) * if (i < tokens.size) part(i) else 1f
        val xs = FloatArray(tokens.size)
        val shown = BooleanArray(tokens.size) { true }
        var end = -clear
        for ((i, t) in tokens.withIndex()) {
            val column = columnOf(i)
            xs[i] = maxOf(column, end + clear)
            if (t is Chord) end = xs[i] + chordWidth(i)
            else shown[i] = xs[i] < column + (columnOf(i + 1) - column) * 0.7f && xs[i] + clear * 0.6f <= width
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
        return Flow(IntArray(0), FloatArray(0), row, x, if (widths.isEmpty()) 0 else line + 1)
    }

    /** Chords [widths] wide one after another, [gap] apart, in rows: the first [first] wide, the others [room]. */
    fun chordRows(widths: List<Float>, gap: Float, first: Float, room: Float): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = 0
        var end = 0f
        for ((i, w) in widths.withIndex()) {
            if (i > start && end + gap + w > (if (out.isEmpty()) first else room)) { out += start until i; start = i }
            end = if (i == start) w else end + gap + w
        }
        if (widths.isNotEmpty()) out += start..widths.lastIndex
        return out
    }

    /**
     * A word of a lyric line ([text], a trailing space kept), never broken, and the chords that change on it ([chords]:
     * their indices), each over the letter [at] of it: its start, or a syllable's. Empty: a chord after the words.
     */
    data class Word(val text: String, val chords: List<Int> = emptyList(), val at: List<Int> = emptyList())

    /**
     * A lyric line sung from [startMs] to [endMs], word by word, with chords changing at [chordMs] (in order) over them:
     * each where the share of the line sung by then falls, at the start of a word close by that has none yet, else of
     * the syllable it falls in, with a chord already there beside it. One changing as the line starts ([START_MS]) is
     * over its first word; chords past [endMs] stand after the words, those over before it starts ahead of them.
     */
    fun words(text: String, startMs: Long, endMs: Long, chordMs: List<Long>): List<Word> {
        val starts = text.indices.filter { i -> text[i] != ' ' && (i == 0 || text[i - 1] == ' ' || isSign(text[i]) || isSign(text[i - 1]) && text[i].isLetterOrDigit()) }
        if (starts.isEmpty()) return chordMs.indices.map { Word("", listOf(it), listOf(0)) }
        val ends = starts.drop(1) + text.length
        val places = starts.indices.map { w -> syllables(text.substring(starts[w], ends[w]).trimEnd()).map { starts[w] + it } }
        val length = (endMs - startMs).coerceAtLeast(1)
        val chords = List(starts.size) { ArrayList<Int>() }
        val at = List(starts.size) { ArrayList<Int>() }
        val after = ArrayList<Int>()
        // Of the chords played before the words begin, the last is the one they begin on; the others stand ahead of them
        val before = chordMs.indices.filter { i -> i + 1 < chordMs.size && chordMs[i + 1] <= startMs }
        var last = -1
        for ((i, ms) in chordMs.withIndex()) {
            if (i < before.size) continue
            if (ms >= endMs && ms > startMs) { after += i; continue }
            val wanted = if (i == before.size && ms - startMs <= START_MS) 0.0 else ((ms - startMs).toDouble() / length).coerceIn(0.0, 1.0) * text.length
            val near = starts.filter { it > last && kotlin.math.abs(it - wanted) <= NEAR_LETTERS }.minByOrNull { kotlin.math.abs(it - wanted) }
            val place = near ?: places.flatten().last { it <= maxOf(wanted, starts.first().toDouble()) }.coerceAtLeast(last)
            val w = starts.indexOfLast { it <= place }
            chords[w] += i
            at[w] += place - starts[w]
            last = place
        }
        return before.map { Word("", listOf(it), listOf(0)) } + starts.indices.map { w -> Word(text.substring(starts[w], ends[w]), chords[w], at[w]) } + after.map { Word("", listOf(it), listOf(0)) }
    }

    /** A chord changing this soon after a line's start is the one it starts on. */
    const val START_MS = 400L

    /** A chord this many letters from a word's start is taken to change on it: where in a line a word is sung is a guess. */
    private const val NEAR_LETTERS = 3

    /** [text]'s words as they are put to notes: scripts that write no spaces sign by sign (or word by word, where known), and none endless. */
    fun sungWords(text: String): List<String> = text.split(' ').filter { it.isNotBlank() }.flatMap { word ->
        when {
            word.any(::isSign) -> {
                val starts = word.indices.filter { i -> i == 0 || isSign(word[i]) || isSign(word[i - 1]) && word[i].isLetterOrDigit() }
                starts.mapIndexed { i, s -> word.substring(s, starts.getOrElse(i + 1) { word.length }) }
            }
            word.length <= LONGEST_WORD -> listOf(word)
            else -> cut(word, java.text.BreakIterator.getLineInstance()).flatMap { if (it.length <= LONGEST_WORD) listOf(it) else cut(it, java.text.BreakIterator.getCharacterInstance()).chunkedWithin(LONGEST_WORD) }
        }
    }

    private fun cut(text: String, at: java.text.BreakIterator): List<String> {
        at.setText(text)
        return generateSequence(at.first()) { at.next() }.takeWhile { it != java.text.BreakIterator.DONE }.toList().zipWithNext { a, b -> text.substring(a, b) }
    }

    private fun List<String>.chunkedWithin(most: Int): List<String> = fold(ArrayList<String>()) { out, s ->
        if (out.isNotEmpty() && out.last().length + s.length <= most) out[out.lastIndex] = out.last() + s else out += s
        out
    }

    /** Longer than any word that is sung. */
    private const val LONGEST_WORD = 24

    /** A letter that is a syllable of its own, of a script that writes no spaces. */
    private fun isSign(c: Char): Boolean = c in '\u3040'..'\u30FF' || c in '\u3400'..'\u9FFF' || c in '\uAC00'..'\uD7AF'

    private val VOWELS = "aeiouy\u00F8\u00E6\u0153\u0131".toSet()
    /** Letters written together for one sound, and those that begin a syllable together. */
    private val TOGETHER = ("ch sh th ph wh gh ck qu cz sz rz dz " +
        "bl br cl cr dr fl fr gl gr kl kr pl pr tr vr wr sk sl sm sn sp st sw tw").split(' ').toSet()

    /**
     * Where the syllables of [word] start, its own start first. Each holds a vowel (of any Latin script, neighbouring
     * vowels one); a consonant, or two sounded together, go with the vowel after them. Where the spelling doesn't say
     * (a last "e" that may be silent, other scripts), no syllable.
     */
    fun syllables(word: String): List<Int> {
        val letters = word.map { c -> java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD).first().lowercaseChar() }
        fun isVowel(i: Int): Boolean = letters[i] in VOWELS &&
            !(letters[i] == 'y' && i + 1 < letters.size && letters[i + 1] in VOWELS && (i == 0 || letters[i - 1] !in VOWELS)) && !(letters[i] == 'u' && i > 0 && letters[i - 1] == 'q')
        // The last letters a "silent e" may be in: "time", "times", "loved"
        val end = word.indexOfLast { it.isLetter() } + 1
        val mute = when {
            end >= 2 && word[end - 1] == 'e' -> end - 1
            end >= 3 && word[end - 2] == 'e' && word[end - 1] in "sd" -> end - 2
            else -> -1
        }.takeIf { it > 0 && !isVowel(it - 1) } ?: -1
        val out = arrayListOf(0)
        var vowel = -1
        for (i in letters.indices) {
            if (!isVowel(i) || i == mute) continue
            if (vowel >= 0 && i > vowel + 1) {
                val apart = (vowel + 1 until i).lastOrNull { !word[it].isLetter() && word[it] != '\'' && word[it] != '\u2019' }
                out += when {
                    apart != null -> apart + 1
                    i - vowel == 2 -> i - 1
                    "${letters[i - 2]}${letters[i - 1]}" in TOGETHER -> i - 2
                    else -> i - 1
                }
            }
            vowel = i
        }
        return out
    }

    /**
     * [words] with none too much for a line [room] wide: the chords past it of a word with several go on after the word, and
     * a word wider itself (a script that writes no spaces, or a made-up one) is written in parts. [width]: of a text as drawn.
     */
    fun within(words: List<Word>, width: (String) -> Float, chordWidth: (Int) -> Float, pad: Float, room: Float): List<Word> = words.flatMap { word ->
        val text = word.text.trimEnd()
        val wide = if (text.isEmpty()) 0f else width(text)
        if (wide > room && text.length > 1) {
            // A chord near a part's end has its room too
            val free = (room - (word.chords.maxOfOrNull(chordWidth) ?: 0f)).coerceAtLeast(room * 0.4f)
            val most = (text.length * free / wide * 0.9f).toInt().coerceAtLeast(1)
            val letters = java.text.BreakIterator.getCharacterInstance().apply { setText(text) }
            val cuts = arrayListOf(0)
            while (text.length - cuts.last() > most) cuts += letters.preceding(cuts.last() + most + 1).takeIf { it > cuts.last() } ?: letters.following(cuts.last())
            val ends = cuts.drop(1) + word.text.length
            return@flatMap within(cuts.indices.map { i ->
                val of = word.at.indices.filter { word.at[it] >= cuts[i] && (word.at[it] < ends[i] || i == cuts.lastIndex) }
                Word(word.text.substring(cuts[i], ends[i]), of.map { word.chords[it] }, of.map { word.at[it] - cuts[i] })
            }, width, chordWidth, pad, room)
        }
        if (word.chords.size < 2) return@flatMap listOf(word)
        // The first may stand anywhere over the word, the others at least this far on
        var end = word.at[0] * (if (text.isEmpty()) 0f else wide / text.length) + chordWidth(word.chords[0])
        val kept = 1 + word.chords.drop(1).takeWhile { end += pad + chordWidth(it); end <= room * 0.95f }.size
        if (kept == word.chords.size) listOf(word)
        else listOf(Word(word.text, word.chords.take(kept), word.at.take(kept))) + word.chords.drop(kept).map { Word("", listOf(it), listOf(0)) }
    }

    /** Whether [text] is read from the right: by its first letter. */
    fun isRtl(text: String): Boolean = text.firstOrNull { it.isLetter() }?.let { Character.getDirectionality(it) }
        .let { it == Character.DIRECTIONALITY_RIGHT_TO_LEFT || it == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }

    /** Where each word and each chord of a line stands: its row of the wrapped line (of [rows]) and its left edge. */
    class Flow(val wordRow: IntArray, val wordX: FloatArray, val chordRow: IntArray, val chordX: FloatArray, val rows: Int)

    /**
     * The [words] of a line one after another within [room], wrapped between them: each chord over its letter
     * ([letterX]: how far into the word), or [pad] after the chord before it. A word with a chord of its own comes past
     * the chords before and [pad], so chords never meet, and so does any word after one with several, so each is seen to
     * be that word's; a single chord may reach over the words after it. No word is pulled apart. [wordWidth] counts the space after the word when asked to.
     */
    fun flow(words: List<Word>, wordWidth: (word: Int, spaced: Boolean) -> Float, letterX: (word: Int, letter: Int) -> Float, chordWidth: (Int) -> Float, pad: Float, room: Float): Flow {
        val row = IntArray(words.size)
        val x = FloatArray(words.size)
        val chords = words.sumOf { it.chords.size }
        val chordRow = IntArray(chords)
        val chordX = FloatArray(chords)
        var line = 0
        var at = 0f
        /** Where the last chord of the row ends. */
        var taken = -pad
        for ((w, word) in words.withIndex()) {
            if (word.chords.isNotEmpty() || w > 0 && words[w - 1].chords.size > 1) at = maxOf(at, taken + pad)
            var end = -pad
            val xs = word.chords.indices.map { k -> maxOf(letterX(w, word.at[k]), end + pad).also { end = it + chordWidth(word.chords[k]) } }
            if (at > 0f && at + maxOf(wordWidth(w, false), end) > room) { line++; at = 0f; taken = -pad }
            row[w] = line
            x[w] = at
            for ((k, c) in word.chords.withIndex()) { chordRow[c] = line; chordX[c] = at + xs[k] }
            if (word.chords.isNotEmpty()) taken = at + end
            at += wordWidth(w, true)
        }
        return Flow(row, x, chordRow, chordX, if (words.isEmpty()) 0 else line + 1)
    }

    /** [flow], its rows about as long as each other where it takes more than one: no word is left alone on the last. */
    fun balancedFlow(words: List<Word>, wordWidth: (word: Int, spaced: Boolean) -> Float, letterX: (word: Int, letter: Int) -> Float, chordWidth: (Int) -> Float, pad: Float, room: Float): Flow {
        val full = flow(words, wordWidth, letterX, chordWidth, pad, room)
        if (full.rows < 2) return full
        var best = full
        var low = room / full.rows * 0.5f
        var high = room
        repeat(8) {
            val middle = (low + high) / 2
            val set = flow(words, wordWidth, letterX, chordWidth, pad, middle)
            if (set.rows == full.rows) { best = set; high = middle } else low = middle
        }
        return best
    }

    // -- Pages -------------------------------------------------------------------------------------------------------

    /**
     * A row of the chart to be put on a page: [height] high with [gap] over it (none at the top of a column); the name
     * of section [section] ([isHeading], with its first music beside it: [hasMusic]), or a line of it.
     */
    class PageItem(val section: Int, val height: Float, val gap: Float, val isHeading: Boolean = false, val hasMusic: Boolean = false)

    /** The items [items] down one column; [isContinued]: the section they begin in started before, its name stands over them again. */
    data class PageColumn(val items: IntRange, val isContinued: Boolean)

    /**
     * [items] on pages of [columns] (1 or 2), down the left one, then the right, then on to the next page; a page's
     * columns are [room] high. Nothing is split or lost, only an item taller than a whole column reaches past it. A
     * section broken between columns has two lines at least on either side, where it can. With [wholeSections] a section that fits a column stays
     * in one, unless over a third of the column before would stay empty. A column beginning within a section has its
     * name again, [again] high (0: none). The last page's two columns are about as high as each other.
     */
    fun pages(items: List<PageItem>, columns: Int, wholeSections: Boolean, again: (section: Int) -> Float, room: (page: Int) -> Float): List<List<PageColumn>> {
        val n = items.size
        val starts = IntArray(n)
        val ends = IntArray(n)
        for (i in 0 until n) starts[i] = if (i > 0 && items[i].section == items[i - 1].section) starts[i - 1] else i
        for (i in n - 1 downTo 0) ends[i] = if (i + 1 < n && items[i + 1].section == items[i].section) ends[i + 1] else i + 1
        fun within(at: Int) = at in 1 until n && starts[at] < at
        fun isContinued(at: Int) = within(at) && items[starts[at]].isHeading && again(items[at].section) > 0f
        fun height(from: Int, until: Int): Float {
            var h = if (isContinued(from)) again(items[from].section) + items[from].gap else 0f
            for (i in from until until) h += items[i].height + if (i > from) items[i].gap else 0f
            return h
        }
        /** How many lines of music stand from [from] to [until]. */
        fun lines(from: Int, until: Int) = (from until until).count { !items[it].isHeading || items[it].hasMusic }
        /** Whether a column begun at [from] may end before [at]: not where that leaves a single line of several, on either side. */
        fun mayEnd(from: Int, at: Int) = !within(at) || lines(maxOf(from, starts[at]), at) >= 2 && lines(at, ends[at]) >= 2
        fun end(from: Int, room: Float, next: Float): Int {
            var most = from + 1
            while (most < n && height(from, most + 1) <= room) most++
            if (most >= n) return n
            var at = most
            while (at > from && !mayEnd(from, at)) at--
            if (at <= from) return most
            if (wholeSections && within(at)) {
                val start = starts[at]
                if (start > from && height(start, ends[at]) <= next && room - height(from, start) <= room / 3) return start
            }
            return at
        }
        val out = ArrayList<List<PageColumn>>()
        fun column(from: Int, until: Int) = PageColumn(from until until, isContinued(from))
        var at = 0
        while (at < n) {
            val high = room(out.size)
            if (columns < 2) {
                val until = end(at, high, room(out.size + 1))
                out += listOf(column(at, until))
                at = until
                continue
            }
            // All that is left on one page: cut where its two columns come out most alike, rather between sections
            val middle = (at + 1 until n).filter { mayEnd(at, it) && height(at, it) <= high && height(it, n) <= high }
                .minByOrNull { maxOf(height(at, it), height(it, n)) + if (within(it)) high * 0.06f else 0f }
            if (middle != null) {
                out += listOf(column(at, middle), column(middle, n))
                break
            }
            val left = end(at, high, high)
            val right = if (left < n) end(left, high, room(out.size + 1)) else n
            out += if (left < n) listOf(column(at, left), column(left, right)) else listOf(column(at, left))
            at = right
        }
        return out
    }

    /**
     * How large the type of lines [widths] wide is to be for two columns of [half]: the usual (1), or down to nine tenths
     * of it, for all but one in five to fit; those take two rows. Null: they go in one column.
     */
    fun columnType(widths: List<Float>, half: Float): Float? = COLUMN_TYPES.firstOrNull { type -> widths.count { it * type > half } * 100 <= widths.size * 20 }

    private val COLUMN_TYPES = listOf(1f, 0.95f, 0.9f)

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

/**
 * What a song's chord chart lets the user choose of its lyrics, one choice in the settings and for an export: none, beside
 * the chords, or below them. Kept as two settings ([ChordPosition] and whether lyrics are shown), so *off* remembers the place.
 */
enum class ChartLyrics {
    OFF, BESIDE, BELOW;

    /** The place to keep once this is chosen over [kept]: one that says nothing about it leaves it. */
    fun position(kept: ChordPosition, metered: Boolean): ChordPosition = when {
        this == OFF || !metered -> kept
        this == BESIDE -> ChordPosition.BESIDE
        else -> ChordPosition.ABOVE
    }

    companion object {
        /** Without a steady tempo there are no bars to set the words beside. */
        fun choices(metered: Boolean): List<ChartLyrics> = if (metered) entries else listOf(OFF, BELOW)

        fun of(shown: Boolean, position: ChordPosition, metered: Boolean): ChartLyrics =
            if (!shown) OFF else if (metered && position == ChordPosition.BESIDE) BESIDE else BELOW
    }
}

/** Where the chart sets its chords: beside each line of lyrics in bars, or above the syllables. */
enum class ChordPosition {
    BESIDE, ABOVE;

    companion object {
        fun fromName(name: String?): ChordPosition = entries.firstOrNull { it.name == name } ?: BESIDE
    }
}
