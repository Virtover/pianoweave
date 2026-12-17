package com.lumenchord.pianoweave.midi

/**
 * The keys being played, as the piano roll draws them: a MIDI keyboard's and the on-screen keyboard's. Android's
 * [current] is its MidiInputManager; iOS sets its own. Times are [com.lumenchord.pianoweave.util.currentTimeMillis].
 */
interface PlayedKeys {
    /** Pitches held down now; snapshot state, so drawing that reads it follows. */
    val pressedKeys: List<Int>

    /** When [pitch] was last pressed, or 0. */
    fun lastPressAt(pitch: Int): Long

    /** The press of [pitch] wait mode already used for a chord, or 0: it doesn't count for the next. */
    fun consumedPressAt(pitch: Int): Long

    /** The on-screen keyboard: a key touched or let go. */
    fun simulateNoteOn(pitch: Int)

    fun simulateNoteOff(pitch: Int)

    companion object {
        /** No keyboard: nothing pressed, touches ignored (until a platform sets its own). */
        private val none = object : PlayedKeys {
            override val pressedKeys: List<Int> = emptyList()
            override fun lastPressAt(pitch: Int) = 0L
            override fun consumedPressAt(pitch: Int) = 0L
            override fun simulateNoteOn(pitch: Int) {}
            override fun simulateNoteOff(pitch: Int) {}
        }

        var current: PlayedKeys = none
    }
}
