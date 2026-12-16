package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The songbook layout: bars as chords and dots, and chords over the syllables they change on. */
class SongbookTest {

    private val H = ChordChartLayout.HOLD

    @Test
    fun aChordHeldTheWholeBarStandsAlone() {
        assertEquals(listOf(Songbook.Chord(0, 3)), Songbook.tokens(intArrayOf(3, H, H, H)))
        assertEquals(listOf(Songbook.Chord(0, 1), Songbook.Dot(1), Songbook.Chord(2, 2), Songbook.Dot(3)), Songbook.tokens(intArrayOf(1, H, 2, H)))
        assertEquals(listOf(Songbook.Dot(0), Songbook.Chord(1, 2)), Songbook.tokens(intArrayOf(H, 2)))
    }

    @Test
    fun chordsKeepTheirGapsAndDotsTheirRoom() {
        val tokens = Songbook.tokens(intArrayOf(1, 2, H, 3))
        val (xs, width) = Songbook.place(tokens, { 20f }, dot = 13f, chordGap = 8f, dotGap = 4f, pad = 8f)
        assertEquals(listOf(8f, 36f, 60f, 77f), xs.toList())
        assertEquals(105f, width)
        // Never two chords closer than the chord gap, whatever their widths
        val random = Random(3)
        repeat(300) {
            val cells = IntArray(random.nextInt(1, 9)) { if (random.nextBoolean()) H else random.nextInt(0, 5) }
            val t = Songbook.tokens(cells)
            val widths = t.map { random.nextFloat() * 60f + 5f }
            val (x, _) = Songbook.place(t, { c -> widths[t.indexOf(c)] }, 13f, 8f, 4f, 8f)
            for (i in 1 until t.size) {
                val end = x[i - 1] + (if (t[i - 1] is Songbook.Chord) widths[i - 1] else 13f)
                val gap = if (t[i] is Songbook.Chord && t[i - 1] is Songbook.Chord) 8f else if (t[i] is Songbook.Dot && t[i - 1] is Songbook.Dot) 0f else 4f
                assertTrue(x[i] >= end + gap - 0.001f)
            }
        }
    }

    @Test
    fun chordsStandOverTheWordSungAtTheirTime() {
        // Four words over four seconds: a chord at the start, one about half way
        val words = Songbook.words("Morning light is breaking", 0, 4_000, listOf(0, 2_600))
        assertEquals(listOf("Morning ", "light ", "is ", "breaking"), words.map { it.text })
        assertEquals(Songbook.Word("Morning ", listOf(0), listOf(0)), words[0])
        assertEquals(Songbook.Word("breaking", listOf(1), listOf(0)), words[3])
    }

    @Test
    fun aChordWithinAWordStandsOverItsSyllable() {
        fun at(text: String, vararg ms: Long) = Songbook.words(text, 0, 1_000, ms.toList())
        assertEquals(listOf(Songbook.Word("Everywhere", listOf(0, 1), listOf(0, 5))), at("Everywhere", 0, 550))
        // One syllable: side by side over it, the word never parted
        assertEquals(listOf(Songbook.Word("down", listOf(0, 1), listOf(0, 0))), at("down", 0, 800))
        assertEquals(listOf(Songbook.Word("strength", listOf(0, 1, 2), listOf(0, 0, 0))), at("strength", 0, 500, 900))
        // Changing once the words are sung: after them
        assertEquals(listOf(Songbook.Word("down", listOf(0), listOf(0)), Songbook.Word("", listOf(1), listOf(0))), at("down", 0, 1_000))
        assertEquals(listOf(0, 1), at("", 0, 500).flatMap { it.chords })
    }

    @Test
    fun syllablesHoldAVowelEach() {
        fun parts(word: String) = Songbook.syllables(word).let { s -> s.mapIndexed { i, a -> word.substring(a, s.getOrNull(i + 1) ?: word.length) }.joinToString("-") }
        for (word in listOf("down", "strength", "through", "time", "times", "loved", "the", "I'm", "Bóg", "źdźbło".dropLast(1), "pięść", "hmm", "любовь", "42")) assertEquals(word, parts(word))
        assertEquals("mor-ning", parts("morning"))
        assertEquals("a-round", parts("around"))
        assertEquals("to-ge-ther,", parts("together,"))
        assertEquals("well--known", parts("well-known"))
        assertEquals("wie-czór", parts("wieczór"))
        assertEquals("ser-decz-ną", parts("serdeczną"))
        assertEquals("mi-łość", parts("miłość"))
        assertEquals("ma-ña-na", parts("mañana"))
        assertEquals("beyond", parts("beyond"))
    }

    @Test
    fun wordsNeverLoseTextOrChords() {
        val random = Random(11)
        val some = listOf("a", "bb", "ccc", "dddd", "Zażółć", "tak", "everywhere", "歌")
        repeat(500) {
            val text = List(random.nextInt(0, 7)) { some.random(random) }.joinToString(" ")
            val chords = List(random.nextInt(0, 6)) { random.nextLong(-500, 5_000) }.sorted()
            val words = Songbook.words(text, 0, 4_000, chords)
            assertEquals(text, words.joinToString("") { it.text })
            assertEquals(chords.indices.toList(), words.flatMap { it.chords })
            for (w in words) for (at in w.at) assertTrue(at == 0 || at in Songbook.syllables(w.text.trim()))
        }
    }

    @Test
    fun chordsInARowWrapToTheLeftEdge() {
        assertEquals(listOf(0..1, 2..4, 5..5), Songbook.chordRows(List(6) { 20f }, 10f, 60f, 80f))
        assertEquals(listOf(0..0), Songbook.chordRows(listOf(500f), 10f, 60f, 80f))
        assertEquals(emptyList<IntRange>(), Songbook.chordRows(emptyList(), 10f, 60f, 80f))
    }

    @Test
    fun theLyricsChoiceKeepsItsPlaceThroughOffAndThroughSongsWithoutATempo() {
        for (kept in ChordPosition.entries) {
            assertEquals(kept, ChartLyrics.OFF.position(kept, metered = true))
            // Without a steady tempo, below is all there is: choosing it says nothing about other songs
            for (choice in ChartLyrics.choices(metered = false)) assertEquals(kept, choice.position(kept, metered = false))
            for (choice in listOf(ChartLyrics.BESIDE, ChartLyrics.BELOW)) assertEquals(choice, ChartLyrics.of(true, choice.position(kept, metered = true), metered = true))
            assertEquals(ChartLyrics.OFF, ChartLyrics.of(false, kept, metered = true))
            assertEquals(ChartLyrics.BELOW, ChartLyrics.of(true, kept, metered = false))
        }
    }
}
