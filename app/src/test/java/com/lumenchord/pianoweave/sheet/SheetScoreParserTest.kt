package com.lumenchord.pianoweave.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The server's sheet music as the app reads it: a whole answer is read exactly, and anything else (an answer a lost
 * connection cut off, a cache damaged by a power cut, a hostile or broken server) is refused without an exception,
 * so nothing out of bounds ever reaches the drawing.
 */
class SheetScoreParserTest {

    @Test
    fun readsTheServersAnswer() {
        val score = (SheetScoreParser.parse(FIXTURE) as SheetParse.Ok).score
        assertEquals("Fixture", score.title)
        assertEquals(0, score.fifths)
        assertEquals(listOf(16, 12), score.measures.map { it.length })
        assertEquals(3 to 4, score.measures[1].time)
        assertEquals(28, score.totalSteps)
        val fSharp = score.events.flatMap { it.notes }.first { it.pitch == 66 }
        assertEquals(1, fSharp.accidental)
        assertEquals(500L, fSharp.onsetMs)
        val tied = score.events.filter { it.notes.any { n -> n.pitch == 72 } }
        assertTrue(tied[0].tieStart && tied[1].tieStop)
        assertEquals(2, score.events.count { it.isRest })
    }

    @Test
    fun theCursorFollowsTheSongsTime() {
        val score = (SheetScoreParser.parse(FIXTURE) as SheetParse.Ok).score
        assertEquals(0f, score.positionAt(-100), 0f)
        assertEquals(4f, score.positionAt(500), 0.001f)
        assertEquals(5f, score.positionAt(625), 0.001f)
        assertEquals(16f, score.positionAt(2000), 0.001f)
        assertEquals(28f, score.positionAt(10_000), 0f)
        assertEquals(1, score.measureAt(score.positionAt(2100)))
        var previous = -1f
        for (ms in 0L..4000L step 7) {
            val position = score.positionAt(ms)
            assertTrue(position >= previous && position <= score.totalSteps)
            previous = position
        }
    }

    @Test
    fun anAnswerCutOffAnywhereIsRefused() {
        for (length in 0 until FIXTURE.length) {
            val result = SheetScoreParser.parse(FIXTURE.substring(0, length))
            assertTrue("cut at $length: $result", result is SheetParse.Invalid)
        }
    }

    @Test
    fun damagedAnswersNeverThrowAndNeverGiveBadIndices() {
        val random = Random(9)
        val alphabet = "{}[]\",:0123456789-.eE truefalsnul\\"
        repeat(5_000) {
            val text = StringBuilder(FIXTURE)
            repeat(random.nextInt(1, 6)) {
                val at = random.nextInt(text.length)
                when (random.nextInt(3)) {
                    0 -> text.setCharAt(at, alphabet[random.nextInt(alphabet.length)])
                    1 -> text.deleteCharAt(at)
                    else -> text.insert(at, alphabet[random.nextInt(alphabet.length)])
                }
            }
            val result = SheetScoreParser.parse(text.toString())
            if (result is SheetParse.Ok) assertDrawable(result.score)
        }
    }

    @Test
    fun valuesOutOfBoundsAreRefused() {
        val bad = listOf(
            "\"measure\":1," to "\"measure\":7,",                       // a bar that doesn't exist
            "\"duration\":16," to "\"duration\":-16,",
            "\"duration\":8,\"type\":\"half\",\"dots\":0,\"seconds\":2.0" to
                    "\"duration\":99,\"type\":\"half\",\"dots\":0,\"seconds\":2.0", // past the end of its bar
            "\"staff\":2," to "\"staff\":3,",
            "\"pitch\":60," to "\"pitch\":600,",
            "\"step\":\"C\"" to "\"step\":\"H\"",
            "\"type\":\"half\"" to "\"type\":\"breve\"",
            "\"start\":16,\"length\":12" to "\"start\":17,\"length\":12", // a gap between bars
            "\"seconds\":3.5" to "\"seconds\":-1",
            "\"fifths\":0" to "\"fifths\":12",
            "\"start\":20," to "\"start\":2.5,"
        )
        for ((from, to) in bad) {
            assertTrue(from, FIXTURE.contains(from))
            assertTrue("$from -> $to", SheetScoreParser.parse(FIXTURE.replaceFirst(from, to)) is SheetParse.Invalid)
        }
        val deep = "[".repeat(100_000)
        assertTrue(SheetScoreParser.parse(deep) is SheetParse.Invalid)
        assertTrue(SheetScoreParser.parse("null") is SheetParse.Invalid)
        assertTrue(SheetScoreParser.parse("") is SheetParse.Invalid)
    }

    @Test
    fun aNewerFormatAsksForAnUpdate() {
        assertEquals(SheetParse.NewerVersion, SheetScoreParser.parse(FIXTURE.replace("\"version\":1", "\"version\":2")))
    }

    private fun assertDrawable(score: SheetScore) {
        assertTrue(score.measures.isNotEmpty())
        for (event in score.events) {
            val measure = score.measures[event.measure]
            assertTrue(event.start >= measure.start && event.start + event.duration <= measure.start + measure.length)
            assertTrue(event.staff in 1..2)
            event.notes.forEach { assertTrue(it.pitch in 0..127 && it.step in "CDEFGAB") }
        }
    }

    companion object {
        /** Made by the server's own generator (piano-transcription-server, app/sheet_music.py) for a two-bar MIDI file. */
        const val FIXTURE = """{"version":1,"title":"Fixture","divisions":4,"key":{"fifths":0,"mode":"major"},"seconds":3.5,"measures":[{"number":1,"start":0,"length":16,"seconds":0.0,"time":[4,4]},{"number":2,"start":16,"length":12,"seconds":2.0,"time":[3,4]}],"events":[{"staff":1,"measure":0,"start":0,"duration":4,"type":"quarter","dots":0,"seconds":0.0,"notes":[{"pitch":60,"step":"C","alter":0,"octave":4,"onset":0.0},{"pitch":64,"step":"E","alter":0,"octave":4,"onset":0.0}]},{"staff":1,"measure":0,"start":4,"duration":2,"type":"eighth","dots":0,"seconds":0.5,"notes":[{"pitch":66,"step":"F","alter":1,"octave":4,"onset":0.5,"accidental":"sharp"}]},{"staff":1,"measure":0,"start":6,"duration":2,"type":"eighth","dots":0,"seconds":0.75,"notes":[{"pitch":67,"step":"G","alter":0,"octave":4,"onset":0.75}]},{"staff":1,"measure":0,"start":8,"duration":8,"type":"half","dots":0,"seconds":1.0,"notes":[{"pitch":72,"step":"C","alter":0,"octave":5,"onset":1.0}],"tie_start":true},{"staff":2,"measure":0,"start":0,"duration":16,"type":"whole","dots":0,"seconds":0.0,"notes":[{"pitch":48,"step":"C","alter":0,"octave":3,"onset":0.0}]},{"staff":1,"measure":1,"start":16,"duration":4,"type":"quarter","dots":0,"seconds":2.0,"notes":[{"pitch":72,"step":"C","alter":0,"octave":5,"onset":1.0}],"tie_stop":true},{"staff":1,"measure":1,"start":20,"duration":4,"type":"quarter","dots":0,"seconds":2.5,"rest":true},{"staff":1,"measure":1,"start":24,"duration":4,"type":"quarter","dots":0,"seconds":3.0,"rest":true},{"staff":2,"measure":1,"start":16,"duration":8,"type":"half","dots":0,"seconds":2.0,"notes":[{"pitch":43,"step":"G","alter":0,"octave":2,"onset":2.0}]},{"staff":2,"measure":1,"start":24,"duration":4,"type":"quarter","dots":0,"seconds":3.0,"notes":[{"pitch":45,"step":"A","alter":0,"octave":2,"onset":3.0}]}]}"""
    }
}
