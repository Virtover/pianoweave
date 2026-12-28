package com.lumenchord.pianoweave.midi

data class MidiNoteEvent(
    val pitch: Int,        // MIDI note number (e.g. 60 = Middle C)
    val startMs: Long,     // Start time in milliseconds from beginning of song
    val durationMs: Long,  // Duration of note in milliseconds
    val velocity: Int,     // Striking velocity (0-127)
    /** MIDI channel index; 9 (channel 10) holds an ensemble file's drums, which play as piano like the rest. */
    val channel: Int = 0,
    /**
     * How long the sound outlasts the key: the channel's sustain pedal, down when the key comes up, holds it
     * until lifted ([Long.MAX_VALUE]: never lifted). Kept relative, so a copy moved in time keeps it right.
     */
    val pedalHoldMs: Long = 0L,
    /** The file's track it is in. */
    val track: Int = 0,
    /** Which hand plays it ([HandSplitter]); null where the hands aren't told apart. */
    val isLeftHand: Boolean? = null
) {
    /** When the dampers stop this note: the key's end, or the lift of the pedal holding it then. */
    val soundEndMs: Long
        get() {
            val keyEnd = startMs + durationMs
            return if (pedalHoldMs > Long.MAX_VALUE - keyEnd) Long.MAX_VALUE else keyEnd + pedalHoldMs
        }
}

/** MIDI channel index of General MIDI percussion, the drum track of an ensemble file. */
const val DRUM_CHANNEL = 9

/** Drums are off unless a debuggable build has them switched on; release builds never get them. */
fun drumNotesEnabled(debuggable: Boolean, saved: Boolean?): Boolean = debuggable && saved == true

/** [notes] without the drum channel's when [includeDrums] is false; the list itself when it is true. */
fun withoutDrumsUnless(notes: List<MidiNoteEvent>, includeDrums: Boolean): List<MidiNoteEvent> =
    if (includeDrums) notes else notes.filter { it.channel != DRUM_CHANNEL }

/**
 * A span with the sustain pedal (CC64) held down on [channel] (an index, 0 to 15); [endMs] is [Long.MAX_VALUE]
 * if it is never lifted. Like on a MIDI synthesizer, it holds only that channel's notes.
 */
data class SustainPedalSpan(
    val startMs: Long,
    val endMs: Long,
    val channel: Int = 0
)

/**
 * One beat of a song's grid; [isBarStart] on the first beat of each bar. [beatUnit] is the time signature's
 * denominator in force (4: the beat is a quarter note, as in every transcription; 8 in 6/8).
 */
data class Beat(
    val timeMs: Long,
    val isBarStart: Boolean,
    val beatUnit: Int = 4
)

/**
 * A parsed MIDI file: its notes, sorted by start, when the sustain pedal is down, and its [beats] up to the
 * end of the last note. [beats] is empty when the file has no real beat grid, such as a transcription whose
 * beats the server could not trust (left at a fixed 120 BPM in 4/4).
 */
data class MidiSong(
    val notes: List<MidiNoteEvent>,
    val sustainPedal: List<SustainPedalSpan>,
    val beats: List<Beat> = emptyList(),
    /** The file's tracks, which [MidiNoteEvent.track] counts. */
    val tracks: List<HandSplitter.Track> = emptyList()
)

data class PianoPlaybackState(
    val currentPlayheadMs: Long = 0L,
    val speedMultiplier: Float = 1.0f,
    val loopStartMs: Long? = null,
    val loopEndMs: Long? = null,
    val isWaitModeEnabled: Boolean = false
)
