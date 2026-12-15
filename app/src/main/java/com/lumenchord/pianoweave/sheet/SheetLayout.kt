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
    /** With lyrics: a line of words under each system's bass staff ([lyricTop]). */
    val withLyrics: Boolean = false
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

    class System(val index: Int, val top: Float, val measures: List<PlacedMeasure>, val headerWidth: Float) {
        val firstMeasure: Int get() = measures.first().index
        val lastMeasure: Int get() = measures.last().index
    }

    /** Above the treble staff's top line: ledger lines and stems. */
    val topPad = space * 5f
    /** Between the two staves of a system. */
    val staffGap = space * 6f
    val systemHeight = topPad + space * 4f + staffGap + space * 4f + space * 5f + (if (withLyrics) space * LYRIC_ROOM else 0f)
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
        fun naturalWidth(i: Int) = contentEnds[i] + space * RIGHT_PAD

        val built = ArrayList<System>()
        var index = 0
        var top = firstTop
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
            built += System(built.size, top, placed, header)
            top += systemHeight + systemGap
            index = i
        }
        systems = built
        height = top
        systemOfMeasure = IntArray(score.measures.size)
        placedOfMeasure = arrayOfNulls(score.measures.size)
        for (system in systems) for (m in system.measures) {
            systemOfMeasure[m.index] = system.index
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

    // Staff geometry, relative to a system's top
    fun trebleTop(system: System) = system.top + topPad
    fun trebleBottom(system: System) = trebleTop(system) + space * 4f
    fun bassTop(system: System) = trebleBottom(system) + staffGap
    fun bassBottom(system: System) = bassTop(system) + space * 4f
    /** The top of a system's line of words: below the bass staff's ledger lines. */
    fun lyricTop(system: System) = bassBottom(system) + space * 4.4f

    /** Steps (lines and spaces) above the bottom line of [staff]. */
    fun stepsAboveBottom(staff: Int, diatonic: Int): Int = diatonic - if (staff == 1) TREBLE_BOTTOM else BASS_BOTTOM

    fun yOf(system: System, staff: Int, steps: Int): Float =
        (if (staff == 1) trebleBottom(system) else bassBottom(system)) - steps * space / 2f

    private fun leftPadOf(measure: SheetMeasure): Float = space * (1.4f + (if (measure.time != null) 2.6f else 0f))

    /** The room after a start lasting [steps] grid steps: a sixteenth's head and a gap, more for longer notes. */
    private fun spacing(steps: Int, divisions: Int): Float {
        val sixteenths = (steps * 4f / divisions).coerceAtLeast(0.5f)
        val doublings = (ln(sixteenths.toDouble()) / ln(2.0)).toFloat()
        return space * (SIXTEENTH_ROOM + LONGER_ROOM * doublings).coerceAtLeast(1.6f)
    }

    companion object {
        /** Staff spaces a system grows by for its line of words. */
        const val LYRIC_ROOM = 3.4f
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
