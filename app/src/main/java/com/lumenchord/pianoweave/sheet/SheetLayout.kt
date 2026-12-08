package com.lumenchord.pianoweave.sheet

/**
 * Where everything of a [SheetScore] goes on a page [width] wide, in pixels, for a staff space (the gap between two
 * staff lines) of [space]: bars packed into systems of a treble and a bass staff, each system filled to the width
 * but the last. Pure arithmetic, shared by the screen and the PDF export.
 */
class SheetLayout(
    val score: SheetScore,
    val width: Float,
    val space: Float,
    val marginX: Float = space * 2f,
    /** Room above the first system, for a title. */
    val firstTop: Float = 0f
) {
    class PlacedMeasure(val index: Int, val x: Float, val width: Float, val leftPad: Float, val stepWidth: Float)

    class System(val index: Int, val top: Float, val measures: List<PlacedMeasure>, val headerWidth: Float) {
        val firstMeasure: Int get() = measures.first().index
        val lastMeasure: Int get() = measures.last().index
    }

    /** Above the treble staff's top line: ledger lines and stems. */
    val topPad = space * 5f
    /** Between the two staves of a system. */
    val staffGap = space * 6f
    val systemHeight = topPad + space * 4f + staffGap + space * 4f + space * 5f
    val systemGap = space * 1.5f
    val systems: List<System>
    val height: Float

    private val systemOfMeasure: IntArray
    private val placedOfMeasure: Array<PlacedMeasure?>

    /** For each event, the index of the next event on its staff (-1 if none): where a tie goes. */
    val nextOnStaff: IntArray
    /** For each event, the index of the previous event on its staff (-1 if none): where a tie comes from. */
    val previousOnStaff: IntArray

    init {
        val header = space * (1f + CLEF_WIDTH + 0.5f + keyWidth(score.fifths) + 1f)
        val available = (width - marginX * 2 - header).coerceAtLeast(space * 8f)
        val accidentals = BooleanArray(score.measures.size)
        for (event in score.events) if (event.notes.any { it.accidental != null }) accidentals[event.measure] = true

        val built = ArrayList<System>()
        var index = 0
        var top = firstTop
        while (index < score.measures.size) {
            // Natural widths, packed greedily; a bar wider than a whole system gets one to itself
            val natural = ArrayList<Float>()
            var used = 0f
            var i = index
            while (i < score.measures.size) {
                val w = naturalWidth(score.measures[i], accidentals[i])
                if (natural.isNotEmpty() && used + w > available) break
                natural += w
                used += w
                i++
            }
            val isLast = i >= score.measures.size
            val stretch = if (isLast && used < available) 1f else available / used
            var x = marginX + header
            val placed = natural.mapIndexed { k, w ->
                val measure = score.measures[index + k]
                val scaled = w * stretch
                val leftPad = leftPadOf(measure, accidentals[index + k]) * stretch.coerceAtMost(1f)
                val content = scaled - leftPad - space * RIGHT_PAD
                PlacedMeasure(index + k, x, scaled, leftPad, (content / measure.length).coerceAtLeast(0.1f)).also { x += scaled }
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
    }

    fun systemOfMeasure(measure: Int): System = systems[systemOfMeasure[measure.coerceIn(0, systemOfMeasure.size - 1)]]
    fun placed(measure: Int): PlacedMeasure = placedOfMeasure[measure.coerceIn(0, placedOfMeasure.size - 1)]!!

    /** x of grid position [position] in bar [measure]. */
    fun xOf(measure: Int, position: Float): Float {
        val placed = placed(measure)
        return placed.x + placed.leftPad + (position - score.measures[placed.index].start) * placed.stepWidth
    }

    // Staff geometry, relative to a system's top
    fun trebleTop(system: System) = system.top + topPad
    fun trebleBottom(system: System) = trebleTop(system) + space * 4f
    fun bassTop(system: System) = trebleBottom(system) + staffGap
    fun bassBottom(system: System) = bassTop(system) + space * 4f

    /** Steps (lines and spaces) above the bottom line of [staff]. */
    fun stepsAboveBottom(staff: Int, diatonic: Int): Int = diatonic - if (staff == 1) TREBLE_BOTTOM else BASS_BOTTOM

    fun yOf(system: System, staff: Int, steps: Int): Float =
        (if (staff == 1) trebleBottom(system) else bassBottom(system)) - steps * space / 2f

    private fun leftPadOf(measure: SheetMeasure, hasAccidentals: Boolean): Float =
        space * (1.2f + (if (measure.time != null) 2.6f else 0f) + (if (hasAccidentals) 1.4f else 0f))

    private fun naturalWidth(measure: SheetMeasure, hasAccidentals: Boolean): Float =
        leftPadOf(measure, hasAccidentals) + measure.length * space * STEP_WIDTH + space * RIGHT_PAD

    companion object {
        const val CLEF_WIDTH = 3.2f
        const val STEP_WIDTH = 1.25f
        const val RIGHT_PAD = 1.2f
        /** Diatonic numbers ([SheetNote.diatonic]) of the bottom lines: E4 and G2. */
        const val TREBLE_BOTTOM = 5 * 7 + 2
        const val BASS_BOTTOM = 3 * 7 + 4

        /** The key signature's width, in staff spaces. */
        fun keyWidth(fifths: Int): Float = kotlin.math.abs(fifths) * 1.05f
    }
}
