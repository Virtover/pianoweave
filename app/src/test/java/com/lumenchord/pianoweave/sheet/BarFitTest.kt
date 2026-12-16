package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** A bar's chords placed without overlap, and one chord size and bars a row chosen for a whole chart. */
class BarFitTest {

    private val pad = 6f
    private val gap = 3f

    @Test
    fun `chords stand at their beats when there is room`() {
        val xs = BarFit.place(listOf(10f, null, 10f, null), beat = 20f, pad = pad, gap = gap)
        assertEquals(6f, xs[0])
        assertTrue(xs[1].isNaN())
        assertEquals(46f, xs[2])
    }

    @Test
    fun `a chord that runs on pushes the next one after it, never over it`() {
        val xs = BarFit.place(listOf(50f, 10f, null, 10f), beat = 20f, pad = pad, gap = gap)
        assertEquals(59f, xs[1])
        assertEquals(72f, xs[3])
    }

    @Test
    fun `chords move back from the bar's end toward the ones before, never over them`() {
        // A long chord on beat 3 of a narrow bar: it starts earlier than its beat, after the first
        val xs = BarFit.place(listOf(10f, null, 40f, null), beat = 15f, pad = pad, gap = gap, limit = 67f)
        assertEquals(6f, xs[0])
        assertEquals(27f, xs[2])
    }

    @Test
    fun `no two chords ever overlap, at any scale`() {
        val random = Random(7)
        repeat(500) {
            val beats = random.nextInt(1, 9)
            val widths = List(beats) { if (it == 0 || random.nextBoolean()) random.nextFloat() * 80f + 5f else null }
            val width = random.nextFloat() * 200f + 40f
            val scale = BarFit.scale(widths, width, pad, gap, 0.5f)
            val beat = (width - pad * 1.5f) / beats
            val limit = width - pad * 0.5f
            val xs = BarFit.place(widths, beat, pad, gap, scale, limit)
            var end = Float.NEGATIVE_INFINITY
            for (k in widths.indices) widths[k]?.let {
                assertTrue(xs[k] >= end + gap - 0.01f)
                assertTrue(xs[k] >= pad - 0.01f)
                // Never later than its beat would put it, unless the one before runs on
                assertTrue(xs[k] <= maxOf(pad + k * beat, end + gap) + 0.01f)
                end = xs[k] + it * scale
            }
            if (BarFit.fits(widths, width, pad, gap, scale)) assertTrue(end <= limit + 0.6f)
        }
    }

    @Test
    fun `the scale is the largest that fits`() {
        val widths = listOf(60f, null, 60f, null)
        val scale = BarFit.scale(widths, 100f, pad, gap, 0.3f)
        assertTrue(scale < 1f)
        assertTrue(BarFit.fits(widths, 100f, pad, gap, scale))
        assertFalse(BarFit.fits(widths, 100f, pad, gap, scale + 0.01f))
        assertEquals(1f, BarFit.scale(listOf(10f, null, null, null), 100f, pad, gap, 0.3f))
    }

    @Test
    fun `a dense chart gets fewer bars a row before its chords are set small`() {
        val sparse = listOf(listOf<Float?>(30f, null, null, null))
        assertEquals(4 to 1f, BarFit.chart(sparse, 400f, listOf(4, 2), pad, gap, 0.8f, 0.6f))
        // Four chords of 40 in a bar: 100 wide can't hold them at 0.8; 200 can
        val dense = sparse + listOf(listOf<Float?>(40f, 40f, 40f, 40f))
        val (perRow, scale) = BarFit.chart(dense, 400f, listOf(4, 2), pad, gap, 0.8f, 0.6f)
        assertEquals(2, perRow)
        assertEquals(1f, scale)
        // Denser still: the fewest bars, smaller, never under the least
        val denser = sparse + listOf(List<Float?>(8) { 60f })
        val (fewest, small) = BarFit.chart(denser, 400f, listOf(4, 2), pad, gap, 0.8f, 0.6f)
        assertEquals(2, fewest)
        assertEquals(0.6f, small)
    }
}
