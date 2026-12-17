package com.lumenchord.pianoweave.playback

import com.lumenchord.pianoweave.audio.PianoSynth
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SongPlayerTest {
    private class Recorder : PianoSynth {
        val log = mutableListOf<String>()
        override fun noteOn(pitch: Int, velocity: Int) { log += "on $pitch" }
        override fun noteOff(pitch: Int) { log += "off $pitch" }
        override fun stopAllNotes() { log += "all off" }
    }

    private var now = 0L
    private val synth = Recorder()
    private val player = SongPlayer({ synth }, { now })

    private fun advance(ms: Long) { now += ms * 1_000_000; player.step() }

    private val song = listOf(
        MidiNoteEvent(60, 0, 100, 80),
        MidiNoteEvent(64, 50, 100, 80),
        MidiNoteEvent(67, 200, 100, 80, pedalHoldMs = 300),
        MidiNoteEvent(72, 900, 100, 80)
    )

    @Test
    fun playsNotesWhenTheirTimeComesAndStopsThemAtTheirEnd() {
        player.load(song)
        player.play()
        player.step()
        assertEquals(listOf("on 60"), synth.log)
        advance(60)
        assertEquals(listOf("on 60", "on 64"), synth.log)
        advance(50)
        assertEquals(listOf("on 60", "on 64", "off 60"), synth.log)
    }

    @Test
    fun aPedalledNoteRingsUntilThePedalLifts() {
        player.load(song)
        player.seek(200)
        player.play()
        player.step()
        advance(150)
        assertFalse("off 67" in synth.log, "the key is up but the pedal holds it")
        advance(400)
        assertTrue("off 67" in synth.log)
    }

    @Test
    fun speedMovesTheHeadFasterAndPauseHoldsIt() {
        player.load(song)
        player.setSpeed(2f)
        player.play()
        now += 50 * 1_000_000L
        assertEquals(100L, player.headAt())
        player.pause()
        now += 500 * 1_000_000L
        assertEquals(100L, player.headAt())
        assertFalse(player.run.isPlaying)
    }

    @Test
    fun seekingSilencesWhatSoundedAndStartsFromThere() {
        player.load(song)
        player.play()
        player.step()
        player.seek(190)
        assertEquals(listOf("on 60", "off 60"), synth.log)
        advance(20)
        assertEquals(listOf("on 60", "off 60", "on 67"), synth.log)
    }

    @Test
    fun theEndStopsEverythingAndPlayAgainStartsOver() {
        var finished = 0
        player.onFinished = { finished++ }
        player.load(song)
        player.play()
        player.step()
        advance(1_000)
        assertEquals(1, finished)
        assertFalse(player.run.isPlaying)
        assertEquals(player.songDurationMs, player.headAt())
        player.play()
        assertEquals(0L, player.headAt())
    }

    @Test
    fun notesLongPastAreSkippedNotPlayedInAHeap() {
        player.load(song)
        player.play()
        now += 1_000 * 1_000_000L / 4 + 60 * 1_000_000L // 310 ms with no step: 60 and 64 are too late
        player.step()
        assertFalse("on 60" in synth.log)
        assertTrue("on 67" in synth.log)
    }
}
