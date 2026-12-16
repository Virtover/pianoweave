package com.lumenchord.pianoweave.sheet

import kotlin.math.ln

/**
 * Where everything of a [SheetScore] goes on a page [width] wide, in pixels, for a staff space (the gap between two
 * staff lines) of [space]: bars packed into systems of a treble and a bass staff, each system filled to the width
 * but the last. Inside a bar, notes are spaced as engravers do, by how long each lasts but far from in proportion
 * (a sixteenth gets room for its head, a whole note not sixteen times as much), with room for accidentals before
 * a chord. Eighths and sixteenths are beamed by the beat. Pure arithmetic, shared by the screen and the PDF export.
 */
class SheetLayout(
    val score: SheetScore,
    val width: Float,
    val space: Float,
    val marginX: Float = space * 2f,
    /** Room above the first system, for a title. */
    val firstTop: Float = 0f,
    /**
     * The song's words, each under its note: bars are as wide as their words need, and each system's words stand below
     * its lowest note ([System.words]). Null: no words, and no room for any.
     */
    val lyrics: MeasuredLyrics? = null
) {
    /**
     * A bar on its system: [positions] are the grid positions where something starts in it (its start first),
     * [offsets] their x from the bar's left edge, [endOffset] the x of the bar's end position.
     */
    class PlacedMeasure(
        val index: Int,
        val x: Float,
        val width: Float,
        val positions: IntArray,
        val offsets: FloatArray,
        val endOffset: Float
    )

    /** Word [index] of the lyrics at [x], in the [row]th line of words of its system. */
    class PlacedWord(val index: Int, val x: Float, val row: Int)

    class System(
        val index: Int,
        val top: Float,
        val measures: List<PlacedMeasure>,
        val headerWidth: Float,
        /** From [top] down to its last ink; and to the treble staff's top line, and between its two staves. */
        val height: Float,
        val above: Float,
        val gap: Float,
        val words: List<PlacedWord> = emptyList(),
        /** The top of its first line of words, from [top]; and their size (1: the usual). */
        val wordsTop: Float = 0f,
        val wordsScale: Float = 1f
    ) {
        val firstMeasure: Int get() = measures.first().index
        val lastMeasure: Int get() = measures.last().index
    }

    // Room for ledger lines and stems above, below and between the staves: the least, which ordinary music needs.
    // A system whose notes go further gets as much as they take
    private val outerPad = space * 5f
    private val staffGap = space * 6f
    val systemGap = space * 1.5f
    val systems: List<System>
    val height: Float

    private val systemOfMeasure: IntArray
    private val placedOfMeasure: Array<PlacedMeasure?>

    /** For each event, the index of the next event on its staff (-1 if none): where a tie goes. */
    val nextOnStaff: IntArray
    /** For each event, the index of the previous event on its staff (-1 if none): where a tie comes from. */
    val previousOnStaff: IntArray

    /** For each event, its beam group's index in [beams], or -1 when it stands alone (with flags, if any). */
    val beamOf: IntArray
    /** Groups of eighths and sixteenths of one staff in one beat, joined by beams: event indices, in order. */
    val beams: List<IntArray>
    /** For each event, whether its stem goes up: by its own notes, or a beamed group's together. */
    val stemUp: BooleanArray

    init {
        val header = space * (1f + CLEF_WIDTH + 0.5f + keyWidth(score.fifths) + 1f)
        val available = (width - marginX * 2 - header).coerceAtLeast(space * 8f)

        // Each bar's starts, and the room each needs: before a start for its accidentals, after it for its length
        val starts = Array(score.measures.size) { sortedSetOf(score.measures[it].start) }
        val accidentalRoom = Array(score.measures.size) { HashMap<Int, Int>() }
        for (event in score.events) {
            starts[event.measure] += event.start
            val columns = event.notes.count { it.accidental != null }.coerceAtMost(3)
            if (columns > 0) accidentalRoom[event.measure].merge(event.start, columns, ::maxOf)
        }
        val naturalOffsets = arrayOfNulls<FloatArray>(score.measures.size)
        val naturalPositions = arrayOfNulls<IntArray>(score.measures.size)
        val contentEnds = FloatArray(score.measures.size)
        for (i in score.measures.indices) {
            val measure = score.measures[i]
            val positions = starts[i].toIntArray()
            val offsets = FloatArray(positions.size)
            var x = leftPadOf(measure)
            val end = measure.start + measure.length
            for (k in positions.indices) {
                x += (accidentalRoom[i][positions[k]] ?: 0) * space * ACCIDENTAL_WIDTH
                offsets[k] = x
                val next = if (k + 1 < positions.size) positions[k + 1] else end
                x += spacing(next - positions[k], score.divisions)
            }
            naturalPositions[i] = positions
            naturalOffsets[i] = offsets
            contentEnds[i] = x
        }
        // Words: a start of their own where nothing is played, and each as far from the next as it is wide
        val wordsOf = HashMap<Int, List<Int>>()
        val wordGap = space * WORD_GAP
        if (lyrics != null) {
            val words = lyrics.lyrics.words
            wordsOf += words.indices.groupBy { score.measureAt(words[it].position.toFloat()) }
            for ((i, here) in wordsOf) {
                val notes = naturalPositions[i]!!
                val at = naturalOffsets[i]!!
                val end = score.measures[i].let { it.start + it.length }
                fun natural(position: Int): Float {
                    val k = notes.indexOfLast { it <= position }.coerceAtLeast(0)
                    val next = if (k + 1 < notes.size) notes[k + 1] else end
                    val nextX = if (k + 1 < notes.size) at[k + 1] else contentEnds[i]
                    return at[k] + (nextX - at[k]) * (position - notes[k]) / (next - notes[k]).coerceAtLeast(1)
                }
                val widths = here.associate { words[it].position to lyrics.widths[it] }
                val positions = (notes.toList() + widths.keys).distinct().sorted().toIntArray()
                var shift = 0f
                var wordEnd = 0f
                val offsets = FloatArray(positions.size) { k ->
                    val x = natural(positions[k])
                    widths[positions[k]]?.let { width ->
                        shift = maxOf(shift, wordEnd - x)
                        wordEnd = x + shift + width + wordGap
                    }
                    x + shift
                }
                naturalPositions[i] = positions
                naturalOffsets[i] = offsets
                contentEnds[i] = maxOf(contentEnds[i] + shift, wordEnd - space * RIGHT_PAD)
            }
        }
        fun naturalWidth(i: Int) = contentEnds[i] + space * RIGHT_PAD

        // The bars of each system
        val built = ArrayList<List<PlacedMeasure>>()
        var index = 0
        while (index < score.measures.size) {
            // Natural widths, packed greedily; a bar wider than a whole system gets one to itself
            var used = 0f
            var i = index
            while (i < score.measures.size) {
                val w = naturalWidth(i)
                if (i > index && used + w > available) break
                used += w
                i++
            }
            val isLast = i >= score.measures.size
            val stretch = if (isLast && used < available) 1f else available / used
            var x = marginX + header
            val placed = (index until i).map { m ->
                val scaled = naturalWidth(m) * stretch
                // The bar's lead-in (time signature) and end keep their size, or shrink; the notes take the stretch
                val leftPad = leftPadOf(score.measures[m])
                val lead = leftPad * stretch.coerceAtMost(1f)
                val naturalNotes = contentEnds[m] - leftPad
                val notes = (scaled - lead - space * RIGHT_PAD * stretch.coerceAtMost(1f)).coerceAtLeast(space)
                val factor = if (naturalNotes > 0f) notes / naturalNotes else 1f
                val natural = naturalOffsets[m]!!
                val offsets = FloatArray(natural.size) { k -> lead + (natural[k] - leftPad) * factor }
                PlacedMeasure(m, x, scaled, naturalPositions[m]!!, offsets, lead + notes).also { x += scaled }
            }
            built += placed
            index = i
        }
        systemOfMeasure = IntArray(score.measures.size)
        placedOfMeasure = arrayOfNulls(score.measures.size)
        for ((system, measures) in built.withIndex()) for (m in measures) {
            systemOfMeasure[m.index] = system
            placedOfMeasure[m.index] = m
        }
        nextOnStaff = IntArray(score.events.size) { -1 }
        previousOnStaff = IntArray(score.events.size) { -1 }
        val last = intArrayOf(-1, -1, -1)
        for (k in score.events.indices) {
            val staff = score.events[k].staff
            if (last[staff] >= 0) {
                nextOnStaff[last[staff]] = k
                previousOnStaff[k] = last[staff]
            }
            last[staff] = k
        }

        // Beams: runs of eighths and sixteenths, one right after another on a staff, within one beat of one bar
        beamOf = IntArray(score.events.size) { -1 }
        val groups = ArrayList<IntArray>()
        val meters = SheetBeats.meters(score)
        var run = ArrayList<Int>()
        fun close() {
            if (run.size >= 2) {
                for (k in run) beamOf[k] = groups.size
                groups += run.toIntArray()
            }
            run = ArrayList()
        }
        for (k in score.events.indices) {
            val event = score.events[k]
            if (event.isRest || event.value.flags == 0) {
                close()
                continue
            }
            val previous = run.lastOrNull()
            if (previous != null) {
                val before = score.events[previous]
                if (previousOnStaff[k] != previous || before.measure != event.measure ||
                    SheetBeats.beatOf(score, meters, before) != SheetBeats.beatOf(score, meters, event)
                ) close()
            }
            run += k
        }
        close()
        beams = groups

        stemUp = BooleanArray(score.events.size) { k ->
            val event = score.events[k]
            stemGoesUp(event.staff, event.notes)
        }
        for (group in beams) {
            val up = stemGoesUp(score.events[group[0]].staff, group.flatMap { score.events[it].notes })
            for (k in group) stemUp[k] = up
        }
        systems = place(built, header, wordsOf)
        height = (systems.lastOrNull()?.let { it.top + it.height } ?: firstTop) + systemGap
    }

    /**
     * [bars] as systems down the page, as far apart as their ink asks: the notes of the two staves, and of one system
     * and the next, keep clear of each other where they meet, and the words stand on straight lines below everything
     * of their system.
     */
    private fun place(bars: List<List<PlacedMeasure>>, header: Float, wordsOf: Map<Int, List<Int>>): List<System> {
        val clear = space * CLEAR
        val out = ArrayList<System>(bars.size)
        // The system before: how far down its ink goes, from its treble staff's top line; where that line is; its words' end
        var before: Skyline? = null
        var beforeTop = 0f
        var beforeEnd = 0f
        for ((index, measures) in bars.withIndex()) {
            val treble = Skyline(width, space)
            val bass = Skyline(width, space)
            val flat = System(index, 0f, measures, header, 0f, above = 0f, gap = staffGap)
            systemInk(this, flat) { staff, x0, y0, x1, y1 -> (if (staff == 1) treble else bass).add(x0, y0, x1, y1) }
            // The bass was measured with the usual gap between the staves
            val more = maxOf(0f, treble.overlap(bass) + clear)
            val gap = staffGap + more
            val bottom = space * 8f + gap
            val ink = treble.apply { add(bass, more) }

            var wordsTop = 0f
            var wordsEnd = 0f
            var scale = 1f
            var words = emptyList<PlacedWord>()
            if (lyrics != null) {
                val placed = measures.flatMap { m -> wordsOf[m.index].orEmpty().map { it to xOf(m.index, lyrics.lyrics.words[it].position.toFloat()) } }
                scale = wordsScale(placed, lyrics)
                words = setWords(placed, lyrics, scale)
                if (words.isNotEmpty()) {
                    wordsTop = maxOf(ink.lowest + space * UNDER_NOTES, bottom + space * UNDER_STAFF)
                    wordsEnd = wordsTop + (words.maxOf { it.row } + 1) * space * MeasuredLyrics.LINE
                }
            }
            val above = maxOf(outerPad, -ink.highest + space * 0.5f)
            val below = maxOf(bottom + outerPad, ink.lowest + space * 0.5f, wordsEnd)
            val trebleTop = when (val previous = before) {
                null -> firstTop + above
                else -> beforeTop + maxOf(beforeEnd + systemGap + outerPad, previous.overlap(ink) + clear)
            }
            out += System(index, trebleTop - above, measures, header, above + below, above, gap, words, above + wordsTop, scale)
            for (word in words) {
                val y = wordsTop + word.row * space * MeasuredLyrics.LINE
                ink.add(word.x, y, word.x + lyrics!!.widths[word.index] * scale, y + space * MeasuredLyrics.LINE)
            }
            before = ink
            beforeTop = trebleTop
            beforeEnd = maxOf(bottom + outerPad, wordsEnd)
        }
        return out
    }

    /** The size the words of a system are set in: the usual, or smaller if they don't fit their notes on one line. */
    private fun wordsScale(placed: List<Pair<Int, Float>>, lyrics: MeasuredLyrics): Float {
        val right = width - marginX
        val fits = placed.indices.all { i ->
            val end = placed[i].second + lyrics.widths[placed[i].first]
            if (i + 1 < placed.size) end + space * WORD_GAP * 0.6f <= placed[i + 1].second else end <= right + 1f
        }
        return if (fits) 1f else SMALL_WORDS
    }

    /** The words ([placed]: index and x) on as many lines as it takes: never one over another, never cut. */
    private fun setWords(placed: List<Pair<Int, Float>>, lyrics: MeasuredLyrics, scale: Float): List<PlacedWord> {
        val right = width - marginX
        val ends = ArrayList<Float>()
        return placed.map { (index, at) ->
            val wide = lyrics.widths[index] * scale
            val x = minOf(at, right - wide).coerceAtLeast(marginX)
            var row = ends.indexOfFirst { it + space * WORD_GAP * 0.6f <= x }
            if (row < 0) { row = ends.size; ends += 0f }
            ends[row] = x + wide
            PlacedWord(index, x, row)
        }
    }

    /** The note furthest from the middle line decides, as engravers do; an even balance goes down. */
    private fun stemGoesUp(staff: Int, notes: List<SheetNote>): Boolean {
        if (notes.isEmpty()) return true
        var low = Int.MAX_VALUE
        var high = Int.MIN_VALUE
        for (note in notes) {
            val steps = stepsAboveBottom(staff, note.diatonic)
            if (steps < low) low = steps
            if (steps > high) high = steps
        }
        return 4 - low > high - 4
    }

    fun systemOfMeasure(measure: Int): System = systems[systemOfMeasure[measure.coerceIn(0, systemOfMeasure.size - 1)]]
    fun placed(measure: Int): PlacedMeasure = placedOfMeasure[measure.coerceIn(0, placedOfMeasure.size - 1)]!!

    /** x of grid position [position] (fractional, for the cursor) in bar [measure]. */
    fun xOf(measure: Int, position: Float): Float {
        val placed = placed(measure)
        val bar = score.measures[placed.index]
        val positions = placed.positions
        // The last start at or before the position, and the x of the next (or of the bar's end)
        var low = 0
        var high = positions.size - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (positions[mid] <= position) low = mid else high = mid - 1
        }
        val from = positions[low]
        val to = if (low + 1 < positions.size) positions[low + 1] else bar.start + bar.length
        val fromX = placed.offsets[low]
        val toX = if (low + 1 < positions.size) placed.offsets[low + 1] else placed.endOffset
        val fraction = if (to > from) ((position - from) / (to - from)).coerceIn(0f, 1f) else 0f
        return placed.x + fromX + fraction * (toX - fromX)
    }

    // Staff geometry, down the page
    fun trebleTop(system: System) = system.top + system.above
    fun trebleBottom(system: System) = trebleTop(system) + space * 4f
    fun bassTop(system: System) = trebleBottom(system) + system.gap
    fun bassBottom(system: System) = bassTop(system) + space * 4f

    /** The system whose staves are within [reach] of [y], the closest if two are; with [nearest], the closest at any distance. */
    fun systemAt(y: Float, reach: Float, nearest: Boolean = false): System? =
        systems.minByOrNull { away(it, y) }?.takeIf { nearest || away(it, y) <= reach }

    /** The systems by page, whole, as many as fit [first] pixels (from the top of it all) or, on later pages, [other]; at most [most] pages. */
    fun pages(first: Float, other: Float, most: Int): List<List<System>> {
        val pages = ArrayList<List<System>>()
        var from = 0
        while (from < systems.size && pages.size < most) {
            val end = if (pages.isEmpty()) first else systems[from].top + other
            var to = from + 1
            while (to < systems.size && systems[to].let { it.top + it.height } <= end) to++
            pages += systems.subList(from, to)
            from = to
        }
        return pages
    }

    private fun away(system: System, y: Float) = maxOf(trebleTop(system) - y, y - bassBottom(system), 0f)

    /** Steps (lines and spaces) above the bottom line of [staff]. */
    fun stepsAboveBottom(staff: Int, diatonic: Int): Int = diatonic - if (staff == 1) TREBLE_BOTTOM else BASS_BOTTOM

    fun yOf(system: System, staff: Int, steps: Int): Float =
        (if (staff == 1) trebleBottom(system) else bassBottom(system)) - steps * space / 2f

    private fun leftPadOf(measure: SheetMeasure): Float = space * (1.4f + (measure.time?.let { if (maxOf(it.first, it.second) > 9) 4f else 2.6f } ?: 0f))

    /** The room after a start lasting [steps] grid steps: a sixteenth's head and a gap, more for longer notes. */
    private fun spacing(steps: Int, divisions: Int): Float {
        val sixteenths = (steps * 4f / divisions).coerceAtLeast(0.5f)
        val doublings = (ln(sixteenths.toDouble()) / ln(2.0)).toFloat()
        return space * (SIXTEENTH_ROOM + LONGER_ROOM * doublings).coerceAtLeast(1.6f)
    }

    companion object {
        /** Staff spaces between two words, and from the lowest note or the staff down to the words. */
        const val WORD_GAP = 0.8f
        const val UNDER_NOTES = 1f
        const val UNDER_STAFF = 1.6f
        /** Staff spaces kept between the notes of two staves. */
        const val CLEAR = 1f
        /** Words too many for their system are set this small before they take a second line. */
        const val SMALL_WORDS = 0.85f
        const val CLEF_WIDTH = 3.2f
        const val RIGHT_PAD = 1.0f
        /** Staff spaces after a sixteenth, and more for each doubling of the length. */
        const val SIXTEENTH_ROOM = 2.2f
        const val LONGER_ROOM = 1.15f
        /** Staff spaces before a chord, for each column of its accidentals. */
        const val ACCIDENTAL_WIDTH = 1.15f
        /** Diatonic numbers ([SheetNote.diatonic]) of the bottom lines: E4 and G2. */
        const val TREBLE_BOTTOM = 5 * 7 + 2
        const val BASS_BOTTOM = 3 * 7 + 4

        /** The key signature's width, in staff spaces. */
        fun keyWidth(fifths: Int): Float = kotlin.math.abs(fifths) * 1.05f
    }
}

/** How high and how low ink goes along a line [width] wide, in columns of half a staff space; y goes down. */
internal class Skyline(width: Float, space: Float) {
    private val column = space / 2f
    private val top = FloatArray((width / column).toInt() + 1) { Float.POSITIVE_INFINITY }
    private val bottom = FloatArray(top.size) { Float.NEGATIVE_INFINITY }
    val highest: Float get() = top.min()
    val lowest: Float get() = bottom.max()

    fun add(x0: Float, y0: Float, x1: Float, y1: Float) {
        for (i in (x0 / column).toInt().coerceIn(top.indices)..(x1 / column).toInt().coerceIn(top.indices)) {
            top[i] = minOf(top[i], y0)
            bottom[i] = maxOf(bottom[i], y1)
        }
    }

    /** Adds [other], moved down by [by]. */
    fun add(other: Skyline, by: Float) {
        for (i in top.indices) {
            top[i] = minOf(top[i], other.top[i] + by)
            bottom[i] = maxOf(bottom[i], other.bottom[i] + by)
        }
    }

    /** How far [below] must move down to only touch this where they meet, a column to either side counted; negative: it has that much room. */
    fun overlap(below: Skyline): Float {
        var most = Float.NEGATIVE_INFINITY
        for (i in top.indices) for (j in maxOf(0, i - 1)..minOf(top.size - 1, i + 1)) most = maxOf(most, bottom[i] - below.top[j])
        return most
    }
}

/** The beats beams follow: a quarter in most meters, a dotted quarter in 3/8, 6/8, 9/8 and 12/8. */
internal object SheetBeats {
    /** The meter in force in each bar. */
    fun meters(score: SheetScore): Array<Pair<Int, Int>> {
        var current = 4 to 4
        return Array(score.measures.size) { i -> (score.measures[i].time ?: current).also { current = it } }
    }

    fun beatOf(score: SheetScore, meters: Array<Pair<Int, Int>>, event: SheetEvent): Int {
        val (beats, unit) = meters[event.measure]
        val compound = unit == 8 && beats % 3 == 0
        val length = if (compound) score.divisions * 3 / 2 else score.divisions
        return (event.start - score.measures[event.measure].start) / length.coerceAtLeast(1)
    }
}
