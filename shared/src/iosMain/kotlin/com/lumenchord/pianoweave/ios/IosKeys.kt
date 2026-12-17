package com.lumenchord.pianoweave.ios

import androidx.compose.runtime.mutableStateListOf
import com.lumenchord.pianoweave.midi.PlayedKeys
import com.lumenchord.pianoweave.util.currentTimeMillis

/** The keys played on iOS: the on-screen keyboard's, touched on the main thread. */
object IosKeys : PlayedKeys {
    override val pressedKeys = mutableStateListOf<Int>()
    private val lastPress = HashMap<Int, Long>()

    override fun lastPressAt(pitch: Int): Long = lastPress[pitch] ?: 0L

    // No wait mode on iOS yet, so no press is ever used up by a chord
    override fun consumedPressAt(pitch: Int): Long = 0L

    override fun simulateNoteOn(pitch: Int) {
        lastPress[pitch] = currentTimeMillis()
        if (pitch !in pressedKeys) pressedKeys += pitch
    }

    override fun simulateNoteOff(pitch: Int) {
        pressedKeys.remove(pitch)
    }
}
