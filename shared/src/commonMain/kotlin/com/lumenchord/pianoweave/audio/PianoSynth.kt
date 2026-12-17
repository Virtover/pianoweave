package com.lumenchord.pianoweave.audio

/**
 * The piano sound the shared drawing plays (the on-screen keyboard). Android's [current] is its PianoPlayer
 * (FluidSynth); iOS sets its own.
 */
interface PianoSynth {
    fun noteOn(pitch: Int, velocity: Int = 80)

    fun noteOff(pitch: Int)

    fun stopAllNotes()

    companion object {
        private val silent = object : PianoSynth {
            override fun noteOn(pitch: Int, velocity: Int) {}
            override fun noteOff(pitch: Int) {}
            override fun stopAllNotes() {}
        }

        var current: PianoSynth = silent
    }
}
