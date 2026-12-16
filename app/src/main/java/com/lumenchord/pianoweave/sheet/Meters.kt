package com.lumenchord.pianoweave.sheet

/**
 * The beats a player counts in a metre, as the places they start at in the bar: one a unit of 3/4, 5/4 or 2/2; three
 * units long in a compound one (6/8 has two, 12/8 four); and in an odd one of eighths or sixteenths, twos and a three
 * (7/8 is 2+2+3, or another order where the song's chords change so: [grouping]). Plain code, checked by `MetersTest`.
 */
object Meters {
    /** A grid unit's groups in a bar of [meter]: how many units each beat is long. */
    fun groups(meter: Pair<Int, Int>): List<Int> {
        val (count, unit) = meter
        return when {
            unit < 8 || count < 5 -> List(count) { 1 }
            count % 3 == 0 -> List(count / 3) { 3 }
            // As many twos as leave a three (or, 8/8 and the like, two) at the end
            count % 2 == 1 -> List((count - 3) / 2) { 2 } + 3
            else -> List((count - 2) / 3) { 3 }.let { threes -> (threes + List((count - threes.size * 3) / 2) { 2 }).takeIf { it.sum() == count } ?: List(count / 2) { 2 } }
        }
    }

    /** [groups] in the order that has the most of [changes] (places in the bar, in units) start a beat; the usual one where it makes no difference. */
    fun grouping(meter: Pair<Int, Int>, changes: List<Int>): List<Int> {
        val usual = groups(meter)
        if (usual.distinct().size < 2 || changes.isEmpty() || usual.size > 6) return usual
        fun fits(order: List<Int>) = starts(order).toSet().let { at -> changes.count { it in at } }
        return (listOf(usual) + orders(usual)).maxByOrNull(::fits) ?: usual
    }

    /** Where each beat of [groups] starts, in units. */
    fun starts(groups: List<Int>): List<Int> = groups.runningFold(0, Int::plus).dropLast(1)

    /** The metres of [score], the one it is mostly in first; [usual] till one is written. */
    fun of(score: SheetScore, usual: Pair<Int, Int>): List<Pair<Int, Int>> {
        var meter = usual
        return score.measures.map { m -> m.time?.let { meter = it }; meter }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }.ifEmpty { listOf(usual) }
    }

    private fun orders(of: List<Int>): List<List<Int>> =
        if (of.size < 2) listOf(of) else of.distinct().flatMap { first -> orders(of - first).map { listOf(first) + it } }
}
