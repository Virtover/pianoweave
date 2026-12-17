package com.lumenchord.pianoweave.playback

import com.lumenchord.pianoweave.audio.PianoSynth
import com.lumenchord.pianoweave.midi.MidiNoteEvent
import kotlin.concurrent.Volatile

/**
 * Plays a song's notes through a [PianoSynth] by a steady clock, at a speed, from any point: the iOS app's player.
 *
 * Its own thread calls [step] every few milliseconds, so the sound keeps time whatever the screen is drawing; the
 * screen reads [headAt] from the same clock each frame. Commands ([play], [pause], [seek], [setSpeed], [load]) may
 * come from any thread: each is applied under one lock with the steps, and what the screen reads is one immutable
 * [Run], published whole.
 *
 * A note sounds from its start to [MidiNoteEvent.soundEndMs] (its key's end, or the lift of the pedal holding it),
 * so the song's pedal is heard as written. [notes] must be sorted by start, as SimpleMidiReader gives them.
 */
class SongPlayer(
    private val synth: () -> PianoSynth = { PianoSynth.current },
    private val clock: () -> Long
) {
    /** Where the song is and how it moves: [headMs] at [anchorNanos], on at [speed] song ms per real ms while [isPlaying]. */
    class Run(val headMs: Double, val anchorNanos: Long, val speed: Float, val isPlaying: Boolean) {
        fun headAt(now: Long): Double = if (!isPlaying) headMs else headMs + (now - anchorNanos) / 1_000_000.0 * speed
    }

    private val lock = Lock()
    private var notes: List<MidiNoteEvent> = emptyList()
    private var durationMs = 0L

    /** The next note to start, by index in [notes]. */
    private var next = 0

    /** Notes sounding now, by pitch: when each stops (song ms). One per pitch, as a piano key. */
    private val sounding = HashMap<Int, Long>()

    @Volatile
    var run: Run = Run(0.0, 0L, 1f, false)
        private set

    /** Called when the song reaches its end (on the player's thread); it stands still at the end. */
    var onFinished: (() -> Unit)? = null

    val songDurationMs: Long get() = durationMs

    /** The playhead now, in song ms. */
    fun headAt(now: Long = clock()): Long = run.headAt(now).toLong().coerceIn(0L, durationMs)

    /** A new song, from its start, paused; [durationMs] defaults to the end of its last sound. */
    fun load(song: List<MidiNoteEvent>, durationMs: Long = song.maxOfOrNull { it.startMs + it.durationMs } ?: 0L) = lock.with {
        silence()
        notes = song
        this.durationMs = durationMs.coerceAtLeast(0L)
        next = 0
        run = Run(0.0, clock(), run.speed, false)
    }

    fun play() = lock.with {
        val now = clock()
        var head = run.headAt(now)
        // At the end: from the start again
        if (head >= durationMs) head = 0.0
        moveTo(head)
        run = Run(head, now, run.speed, true)
    }

    fun pause() = lock.with {
        val now = clock()
        run = Run(run.headAt(now).coerceIn(0.0, durationMs.toDouble()), now, run.speed, false)
        silence()
    }

    /** Moves to [ms]; what sounded stops, and the notes from there on play as they come. */
    fun seek(ms: Long) = lock.with {
        val head = ms.coerceIn(0L, durationMs).toDouble()
        silence()
        moveTo(head)
        run = Run(head, clock(), run.speed, run.isPlaying)
    }

    fun setSpeed(speed: Float) = lock.with {
        val now = clock()
        run = Run(run.headAt(now), now, speed.coerceIn(MIN_SPEED, MAX_SPEED), run.isPlaying)
    }

    /** Sounds what is due by now and stops what has ended: the player's thread calls it every few milliseconds. */
    fun step() {
        var finished = false
        lock.with {
            val current = run
            if (!current.isPlaying) return@with
            val now = clock()
            val head = current.headAt(now)
            val stopped = sounding.filterValues { it <= head }.keys
            for (pitch in stopped) {
                sounding.remove(pitch)
                synth().noteOff(pitch)
            }
            while (next < notes.size && notes[next].startMs <= head) {
                val note = notes[next++]
                // A note far behind (the thread was held up for long) is skipped, not played late in a heap
                if (head - note.startMs > LATE_LIMIT_MS) continue
                if (note.pitch in sounding) synth().noteOff(note.pitch)
                synth().noteOn(note.pitch, note.velocity.coerceIn(1, 127))
                sounding[note.pitch] = note.soundEndMs
            }
            if (head >= durationMs) {
                silence()
                run = Run(durationMs.toDouble(), now, current.speed, false)
                finished = true
            }
        }
        if (finished) onFinished?.invoke()
    }

    /** The next note to sound from [head]: the first starting at or after it. */
    private fun moveTo(head: Double) {
        var low = 0
        var high = notes.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (notes[mid].startMs < head) low = mid + 1 else high = mid
        }
        next = low
    }

    private fun silence() {
        for (pitch in sounding.keys) synth().noteOff(pitch)
        sounding.clear()
    }

    companion object {
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 2f

        /** How late a note may still be played after its start. */
        const val LATE_LIMIT_MS = 250.0
    }
}
