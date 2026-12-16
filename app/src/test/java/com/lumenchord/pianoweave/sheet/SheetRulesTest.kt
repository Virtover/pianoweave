package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.sheet.GeneratedSongs.Music
import com.lumenchord.pianoweave.sheet.GeneratedSongs.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What always holds of sheet music with lyrics, whatever the song ([GeneratedSongs]) and the width. */
class SheetRulesTest : SheetLayoutChecks() {
    @Test
    fun wordsKeepTheirOrderAndTouchNothing() {
        for (words in Words.entries) for (music in listOf(Music.STEADY, Music.ODD_METRES, Music.TINY, Music.HUGE)) for (seed in 0 until if (music == Music.HUGE) 1 else 3) {
            if (music == Music.HUGE && words !in listOf(Words.NONE, Words.FULL)) continue
            val song = GeneratedSongs.song(words, music, seed)
            val score = GeneratedSongs.withNotes(song, seed)
            val set = SheetLyrics.of(score, song.lyrics)
            // Every word of a line that starts within the music, once and in order
            assertEquals(song.name, song.lyrics.filter { it.startMs < score.endMs }.joinToString("") { it.text }.replace(" ", ""), set.words.joinToString("") { it.text }.replace(" ", ""))
            assertEquals(song.name, set.words.map { it.position }.distinct().sorted(), set.words.map { it.position })
            for (width in listOf(360f, 520f, 1_200f)) {
                val layout = runCatching { SheetLayout(score, width, 10f, lyrics = MeasuredLyrics(set, FloatArray(set.words.size) { set.words[it].text.length * 6f })) }
                    .getOrElse { throw AssertionError("${song.name} at $width", it) }
                try { if (set.words.isEmpty()) checkInk(layout) else check(layout) } catch (e: AssertionError) { throw AssertionError("${song.name} at $width", e) }
                val pages = layout.pages(700f, 760f, 200)
                assertEquals(song.name, layout.systems.map { it.index }, pages.flatten().map { it.index })
                assertTrue(song.name, pages.all { it.isNotEmpty() })
            }
        }
    }
}
