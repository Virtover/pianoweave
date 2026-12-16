package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks of a laid-out sheet that hold for any music. */
abstract class SheetLayoutChecks {
    internal class Box(val system: Int, val staff: Int, val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun meets(other: Box) = left < other.right && other.left < right && top < other.bottom && other.top < bottom
    }

    internal fun SheetLayout.ink(system: SheetLayout.System): List<Box> =
        buildList { systemInk(this@ink, system) { staff, x0, y0, x1, y1 -> add(Box(system.index, staff, x0, y0, x1, y1)) } }

    private fun SheetLayout.wordBoxes(system: SheetLayout.System): List<Box> = system.words.map {
        val y = system.top + system.wordsTop + it.row * space * MeasuredLyrics.LINE
        Box(system.index, 0, it.x, y, it.x + lyrics!!.widths[it.index] * system.wordsScale, y + space * MeasuredLyrics.LINE)
    }

    /** Nothing of one staff touches the other's, nor anything of one system the next's, words included; each system's ink is inside it. */
    internal fun checkInk(layout: SheetLayout) {
        val boxes = layout.systems.map { layout.ink(it) to layout.wordBoxes(it) }
        for (system in layout.systems) {
            val (ink, words) = boxes[system.index]
            for (a in ink) if (a.staff == 1) for (b in ink) if (b.staff == 2) assertTrue(!a.meets(b))
            for (box in ink + words) {
                assertTrue(box.top >= system.top - 0.01f)
                assertTrue(box.bottom <= system.top + system.height + 0.01f)
                for (word in words) assertTrue(box === word || !box.meets(word))
            }
            if (system.index == 0) continue
            val (inkBefore, wordsBefore) = boxes[system.index - 1]
            for (a in inkBefore + wordsBefore) for (b in ink + words) assertTrue(!a.meets(b))
        }
    }

    /** Every word once, in its system, inside it, over no other word, and under every note. */
    internal fun check(layout: SheetLayout) {
        val set = layout.lyrics!!
        assertEquals(set.lyrics.words.indices.toList(), layout.systems.flatMap { it.words }.map { it.index }.sorted())
        for (system in layout.systems) {
            for (word in system.words) assertTrue(layout.score.measureAt(set.lyrics.words[word.index].position.toFloat()) in system.firstMeasure..system.lastMeasure)
            for (row in system.words.groupBy { it.row }.values) for ((a, b) in row.zipWithNext()) assertTrue(a.x + set.widths[a.index] * system.wordsScale < b.x)
            for (word in system.words) assertTrue(word.x + set.widths[word.index] * system.wordsScale <= layout.width - layout.marginX + 1f)
            if (system.words.isNotEmpty()) assertTrue(system.top + system.wordsTop > layout.ink(system).maxOf { it.bottom })
        }
        checkInk(layout)
    }
}

/** Sheet music's lines: as far apart as their notes and words ask, and never closer than usual. */
class SheetLayoutTest : SheetLayoutChecks() {
    private val highest = SheetNote(108, 'C', 0, 8, null, 0)
    private val lowest = SheetNote(21, 'A', 0, 0, null, 0)
    private val middle = SheetNote(72, 'C', 0, 5, null, 0)

    private fun event(start: Int, steps: Int, staff: Int, vararg notes: SheetNote) = SheetEvent(
        staff, start / 16, start, steps, if (steps >= 4) NoteValue.QUARTER else NoteValue.SIXTEENTH, 0, start * 125L, notes.toList(), false, false, false)

    private fun score(bars: Int, events: List<SheetEvent>) = SheetScore("t", 0, false, 4,
        (0 until bars).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) },
        events.sortedWith(compareBy({ it.measure }, { it.staff }, { it.start })), bars * 2_000L)

    /** Bars low in the bass, then bars high in the treble, and so on, one to a system of 400 pixels. */
    private val extremes = score(6, (0 until 6).flatMap { bar ->
        (0 until 16).map { event(bar * 16 + it, 1, if (bar % 2 == 0) 2 else 1, if (bar % 2 == 0) lowest else highest) }
    })

    private fun worded(s: SheetScore, text: String, letter: Float = 9f): SheetLayout {
        val set = SheetLyrics.of(s, listOf(LyricLine(0, text, s.measures.size * 2_000L)))
        return SheetLayout(s, 400f, 10f, lyrics = MeasuredLyrics(set, FloatArray(set.words.size) { set.words[it].text.length * letter }))
    }

    @Test
    fun highNotesKeepClearOfLowOnesAbove() {
        val plain = SheetLayout(extremes, 400f, 10f)
        assertEquals(6, plain.systems.size)
        checkInk(plain)
        // Low over high takes more than usual; high over low, whose far notes face away from each other, as much as usual
        fun SheetLayout.gap(from: Int) = trebleTop(systems[from + 1]) - bassBottom(systems[from])
        assertEquals(115f, plain.gap(1), 0.01f)
        assertTrue(plain.gap(0) > 115f)
        val words = worded(extremes, "down in the valley low and up on the hill so high we sing it again and again until the day is done")
        assertTrue(words.systems.all { it.words.isNotEmpty() })
        checkInk(words)
        assertTrue(words.gap(0) > plain.gap(0))
    }

    @Test
    fun aSecondLineOfWordsHasItsRoom() {
        val layout = worded(extremes, "Extraordinarily straightforward throughout unbelievable congratulations notwithstanding " +
            "extraordinarily straightforward throughout unbelievable congratulations", letter = 20f)
        assertTrue(layout.systems.any { system -> system.words.any { it.row > 0 } })
        checkInk(layout)
    }

    @Test
    fun theStavesMakeRoomForWhatIsBetweenThem() {
        // The treble's lowest and the bass's highest at once, and a chord over both extremes
        val low = SheetNote(48, 'C', 0, 3, null, 0)
        val high = SheetNote(84, 'C', 0, 6, null, 0)
        val s = score(3, listOf(event(0, 4, 1, low), event(0, 4, 2, high), event(16, 4, 1, highest, low), event(16, 4, 2, lowest, high), event(32, 4, 1, middle)))
        val layout = SheetLayout(s, 250f, 10f)
        assertEquals(3, layout.systems.size)
        checkInk(layout)
        assertTrue(layout.systems[0].gap > 60f)
        assertEquals(60f, layout.systems[2].gap, 0f)
    }

    @Test
    fun aTapFindsItsSystemWhateverTheirHeights() {
        val layout = SheetLayout(extremes, 400f, 10f)
        for (system in layout.systems) {
            for (y in listOf(layout.trebleTop(system), layout.bassTop(system), layout.bassBottom(system) + 10f)) assertEquals(system, layout.systemAt(y, 20f))
        }
        val between = (layout.bassBottom(layout.systems[0]) + layout.trebleTop(layout.systems[1])) / 2f
        assertEquals(null, layout.systemAt(between, 20f))
        assertEquals(1, layout.systemAt(between + 5f, 20f, nearest = true)?.index)
    }

    @Test
    fun pagesBreakBetweenSystems() {
        val many = score(60, (0 until 60).flatMap { bar -> (0 until 16).map { event(bar * 16 + it, 1, if (bar % 3 == 0) 2 else 1, if (bar % 3 == 0) lowest else highest) } })
        val layout = SheetLayout(many, 400f, 10f, firstTop = 100f)
        val pages = layout.pages(first = 900f, other = 800f, most = 100)
        assertEquals(layout.systems, pages.flatten())
        for ((i, page) in pages.withIndex()) {
            val from = if (i == 0) 0f else page.first().top
            assertTrue(page.last().let { it.top + it.height } - from <= if (i == 0) 900f else 800f)
        }
    }
}
