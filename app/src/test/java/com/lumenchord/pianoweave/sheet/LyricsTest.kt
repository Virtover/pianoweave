package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lyrics: the server's captions read safely and kept the same on every device; the user's own lines (edited in place,
 * split, joined, moved, pasted) replacing them whole, the later device's standing; and the chart's lines following the
 * words as a chord sheet writes them.
 */
class LyricsTest {
    private val server = """{"source": "captions", "automatic": true, "language": "pl",
        "lines": [{"start": 2.0, "end": 3.9, "text": "Morning light\nis breaking"},
                  {"start": 6.1, "end": 7.5, "text": "  "},
                  {"start": 4.25, "end": 5.0, "text": "drugi wers"},
                  {"start": -1, "end": 2, "text": "bad"},
                  {"start": "x", "text": "bad"}]}"""

    @Test
    fun theServersLyricsAreReadSafely() {
        val lyrics = SongLyrics.fromServer(server)!!
        assertTrue(lyrics.automatic)
        assertEquals("pl", lyrics.language)
        // In order of time, one line each, blanks and broken lines left out
        assertEquals(listOf(LyricLine(2_000, "Morning light is breaking", 3_900), LyricLine(4_250, "drugi wers", 5_000)), lyrics.lines)
        assertEquals(lyrics, SongLyrics.parse(lyrics.toJson()))
        // Two devices that fetched them agree
        assertEquals(lyrics.version, SongLyrics.fromServer(server)!!.version)
        for (bad in listOf("", "[]", "{\"lines\": 3}", "{".repeat(10_000))) assertNull(bad.take(20), SongLyrics.fromServer(bad))
        assertNull(SongLyrics.parse(lyrics.toJson().replace("\"version\":1", "\"version\":2")))
        assertTrue(Lyrics.isNewer(lyrics.toJson().replace("\"version\":1", "\"version\":2")))
    }

    @Test
    fun theUsersLyricsReplaceTheCaptionsAndTheLaterStands() {
        val captions = SongLyrics.fromServer(server)!!
        assertEquals(captions.lines, Lyrics.shown(captions, null))
        val mine = LyricEdits(10, listOf(LyricLine(1_000, "Moje")))
        assertEquals(mine.lines, Lyrics.shown(captions, mine))
        assertFalse(Lyrics.isCaptions(mine))
        val reset = LyricEdits(20, emptyList(), isReset = true)
        assertEquals(captions.lines, Lyrics.shown(captions, reset))
        assertEquals(reset, mine.merge(reset))
        assertEquals(reset, reset.merge(mine))
        assertEquals(mine, LyricEdits.parse(mine.toJson()))
    }

    private val lines = listOf(LyricLine(1_000, "one two three"), LyricLine(5_000, "four"), LyricLine(9_000, "five"))

    @Test
    fun linesAreEditedSplitJoinedMovedAndRemoved() {
        assertEquals("ONE", Lyrics.withText(lines, 0, " ONE ")[0].text)
        assertEquals(2, Lyrics.withText(lines, 0, "  ").size)
        val split = Lyrics.split(lines, 0, 4, 3_000)
        assertEquals(listOf("one", "two three", "four", "five"), split.map { it.text })
        assertEquals(3_000, split[1].startMs)
        // Never at the line's own start or past the next line, never leaving an empty half
        assertEquals(lines, Lyrics.split(lines, 0, 4, 5_000))
        assertEquals(lines, Lyrics.split(lines, 0, 0, 3_000))
        assertEquals("one two three", Lyrics.joinNext(split, 0)[0].text)
        assertEquals(6_000, Lyrics.moveStart(lines, 1, 6_000)[1].startMs)
        assertEquals(lines, Lyrics.moveStart(lines, 1, 9_000))
        assertEquals(lines, Lyrics.moveStart(lines, 1, 1_000))
        assertEquals(listOf("one two three", "five"), Lyrics.remove(lines, 1).map { it.text })
        assertEquals(listOf(1_000L, 3_000L, 5_000L, 9_000L), Lyrics.add(lines, 3_000, "new").map { it.startMs })
        assertEquals(lines, Lyrics.add(lines, 5_000, "same start"))
    }

    @Test
    fun aPastedTextIsSpreadOverTheLinesTimings() {
        val text = "First\n\nSecond\n  Third  \nFourth\nFifth"
        // Over three timings and one more chart line: the fifth joins the last
        val pasted = Lyrics.paste(text, listOf(1_000, 5_000, 9_000), listOf(0, 4_000, 12_000))
        // One line more than there are times: spread over them, none joined or lost
        assertEquals(listOf(1_000L, 4_200L, 7_400L, 10_200L, 12_600L), pasted.map { it.startMs })
        assertEquals(listOf("First", "Second", "Third", "Fourth", "Fifth"), pasted.map { it.text })
        // No lines yet: over the chart's lines
        assertEquals(listOf(0L, 4_000L), Lyrics.paste("a\nb", emptyList(), listOf(0, 4_000, 8_000)).map { it.startMs })
        assertTrue(Lyrics.paste(" \n ", listOf(1_000), emptyList()).isEmpty())
        assertTrue(Lyrics.paste("", listOf(1_000), listOf(2_000)).isEmpty())
        // Equally many, and fewer: the words replaced, no old line left
        assertEquals(listOf(1_000L to "a", 5_000L to "b"), Lyrics.paste("a\nb", listOf(1_000, 5_000), listOf(9_000)).map { it.startMs to it.text })
        assertEquals(listOf(1_000L to "a"), Lyrics.paste("a", listOf(1_000, 5_000), listOf(9_000)).map { it.startMs to it.text })
        // What is counted is what is kept
        assertEquals(4, LyricEdits(1, Lyrics.paste("a\nb\nc\nd", listOf(1_000, 5_000), emptyList())).lines.size)
    }

    /** Sixteen bars of 4/4, two seconds each; a verse 0–8 and a chorus 8–16. */
    private fun layout(lyrics: List<LyricLine>): ChordChartLayout {
        val measures = (0 until 16).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        val score = SheetScore("t", 0, false, 4, measures, emptyList(), 32_000L)
        val chart = ChordChartParser.parse(ChordChartTest.CHART, 16)!!
        val sections = listOf(ChartSection("verse", 1, 0, 0, 8, null, null), ChartSection("chorus", 0, 1, 8, 16, null, null))
        return ChordChartLayout(score, chart, sections, lyrics)
    }

    @Test
    fun theChartsLinesFollowTheWords() {
        val rows = layout(listOf(
            LyricLine(1_900, "pickup into bar 2"),    // just before bar 2's line: it belongs to bar 2
            LyricLine(3_000, "same line, captions split it"),
            LyricLine(8_200, "bar 5"),
            LyricLine(18_200, "a bar into the chorus: a line of its own")
        )).lyricRows
        assertEquals(listOf(0..0, 1..3, 4..7, 8..8, 9..15), rows.map { it.bars })
        assertEquals(listOf(emptyList(), listOf(0, 1), listOf(2), emptyList(), listOf(3)), rows.map { it.lyrics })
        assertEquals(listOf(0, 0, 0, 1, 1), rows.map { it.section })
    }

    @Test
    fun withoutWordsLongLinesAreCut() {
        // Eight bars a section: lines of their own; a longer stretch without words is cut in fours
        assertEquals(listOf(0..7, 8..15), layout(emptyList()).lyricRows.map { it.bars })
        assertEquals(listOf(0..0, 1..2, 3..7, 8..15),
            layout(listOf(LyricLine(2_000, "a"), LyricLine(6_000, "b"))).lyricRows.map { it.bars })
        // Sixteen bars in no section, words only at the start: the rest cut in fours
        val measures = (0 until 16).map { SheetMeasure(it + 1, it * 16, 16, it * 2_000L, if (it == 0) 4 to 4 else null) }
        val score = SheetScore("t", 0, false, 4, measures, emptyList(), 32_000L)
        val bare = ChordChartLayout(score, ChordChartParser.parse(ChordChartTest.CHART, 16)!!, emptyList(), listOf(LyricLine(0, "a"), LyricLine(2_000, "b")))
        assertEquals(listOf(0..15), bare.lyricRows.map { it.bars })
        assertEquals(listOf(0..3, 4..7, 8..11, 12..15), ChordChartLayout(score, ChordChartParser.parse(ChordChartTest.CHART, 16)!!, emptyList()).lyricRows.map { it.bars })
    }
    @Test
    fun wordsStandUnderTheBeatTheyAreSungOn() {
        // Bars of four beats, two seconds each: a beat is half a second
        val layout = layout(emptyList())
        val line = listOf(4, 5, 6, 7)
        assertEquals(0 to 0, layout.wordsPlace(line, 8_000))
        assertEquals(0 to 2, layout.wordsPlace(line, 9_000))
        // Sung a little ahead of a beat: that beat; ahead of the next bar: its first
        assertEquals(1 to 1, layout.wordsPlace(line, 10_400))
        assertEquals(1 to 0, layout.wordsPlace(line, 9_900))
        // A pickup before the line, and words after it
        assertEquals(0 to 0, layout.wordsPlace(line, 7_800))
        assertEquals(3 to 3, layout.wordsPlace(line, 15_900))
    }
}
