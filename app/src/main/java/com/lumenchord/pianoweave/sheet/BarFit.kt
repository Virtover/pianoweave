package com.lumenchord.pianoweave.sheet

/**
 * Where a bar's chords stand, as a chord sheet writes them: each at its beat, or, when the chord before runs on past
 * that beat, just after it (and back toward it where the bar's end comes first), so no two ever overlap; and how small the chords must be set for a bar of a given width to
 * hold them all. Widths are the chords' set at full size ([fits] and [scale] take them smaller in proportion), null
 * where a beat holds the chord before. Plain code, so `BarFitTest` checks it on the JVM; the chord view draws by it.
 */
object BarFit {

    /**
     * The left edge of each chord in a bar of beats [beat] wide, starting [pad] in, [gap] between chords; NaN
     * where none starts. Each stands at its beat, or just after the chord before when that runs on; where the bar's end
     * ([limit]) would cut the last ones, they move back toward the chords before them (never over them, never before
     * [pad]), so a bar holds whatever its chords' widths and gaps allow.
     */
    fun place(widths: List<Float?>, beat: Float, pad: Float, gap: Float, scale: Float = 1f, limit: Float = Float.POSITIVE_INFINITY): FloatArray {
        val xs = FloatArray(widths.size) { Float.NaN }
        val ks = widths.indices.filter { widths[it] != null }
        var end = Float.NEGATIVE_INFINITY
        for (k in ks) {
            xs[k] = maxOf(pad + k * beat, end + gap)
            end = xs[k] + widths[k]!! * scale
        }
        // Back from the end: each no further right than leaves room for the ones after it
        var right = limit
        for (k in ks.reversed()) {
            xs[k] = minOf(xs[k], right - widths[k]!! * scale)
            right = xs[k] - gap
        }
        // And never before the bar's start or over the one before
        end = Float.NEGATIVE_INFINITY
        for (k in ks) {
            xs[k] = maxOf(xs[k], pad, end + gap)
            end = xs[k] + widths[k]!! * scale
        }
        return xs
    }

    /** Whether the chords, set at [scale], stand in a bar [width] wide: one after another, with their gaps. */
    fun fits(widths: List<Float?>, width: Float, pad: Float, gap: Float, scale: Float): Boolean {
        val set = widths.filterNotNull()
        if (set.isEmpty()) return true
        return pad + set.sum() * scale + gap * (set.size - 1) <= width - pad * 0.5f + 0.5f
    }

    /** The largest scale, from 1 down to [min], at which the chords fit a bar [width] wide ([min] when even that won't). */
    fun scale(widths: List<Float?>, width: Float, pad: Float, gap: Float, min: Float): Float {
        if (fits(widths, width, pad, gap, 1f)) return 1f
        if (!fits(widths, width, pad, gap, min)) return min
        var low = min
        var high = 1f
        repeat(16) {
            val mid = (low + high) / 2f
            if (fits(widths, width, pad, gap, mid)) low = mid else high = mid
        }
        return low
    }

    /**
     * Bars a row and one chord scale for a whole chart: the most bars a row of [candidates] (most first) at which every
     * bar holds its chords at [comfortable] or larger, set one size throughout; else the fewest bars, at the scale the
     * densest bar needs (never under [min]). [rowWidth] is the row's room; [bars] each bar's chord widths at full size.
     */
    fun chart(bars: List<List<Float?>>, rowWidth: Float, candidates: List<Int>, pad: Float, gap: Float, comfortable: Float, min: Float): Pair<Int, Float> {
        require(candidates.isNotEmpty())
        var chosen = candidates.last() to min
        for (perRow in candidates) {
            val width = rowWidth / perRow
            val scale = bars.minOfOrNull { scale(it, width, pad, gap, min) } ?: 1f
            if (scale >= comfortable) return perRow to scale
            if (perRow == candidates.last()) chosen = perRow to scale
        }
        return chosen
    }
}
