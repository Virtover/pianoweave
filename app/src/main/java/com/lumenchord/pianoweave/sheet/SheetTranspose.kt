package com.lumenchord.pianoweave.sheet

/**
 * Sheet music in another key, made on the device from the score the server wrote: the key signature moves with
 * the tonic and every note is spelled again as the server spells (app/sheet_music.py `_Speller`): sharps in a key
 * of sharps, flats in a key of flats, and an accidental written where a note differs from the key or from what
 * its line of its staff last had in the bar. [MidiTranspose] moves a MIDI file the same way, so the server's
 * MusicXML of the moved file has the same key and notes.
 */
object SheetTranspose {
    /** The key signature (sharps positive) [fifths] becomes [semitones] higher; whole octaves keep it as it was. */
    fun fifths(fifths: Int, semitones: Int): Int {
        if (Math.floorMod(semitones, 12) == 0) return fifths
        // The major tonic's pitch class is fifths·7 (mod 12), and 7 is its own inverse mod 12
        val tonic = Math.floorMod(fifths * 7 + semitones, 12)
        val moved = tonic * 7 % 12
        // As the server names a key it found: up to six sharps, never more than five flats
        return if (moved > 6) moved - 12 else moved
    }

    /** [pitch] moved [semitones], folded back by octaves into MIDI's 0..127. */
    fun pitch(pitch: Int, semitones: Int): Int {
        var moved = pitch + semitones
        while (moved > 127) moved -= 12
        while (moved < 0) moved += 12
        return moved
    }
}

/** This score [semitones] higher (lower when negative); itself for 0. */
fun SheetScore.transposed(semitones: Int): SheetScore {
    if (semitones == 0) return this
    val newFifths = SheetTranspose.fifths(fifths, semitones)
    val speller = Speller(newFifths)
    var measure = -1
    val moved = events.map { event ->
        // Events are in order of bar, then staff, then start: an accidental holds to the end of its bar
        if (event.measure != measure) {
            measure = event.measure
            speller.newBar()
        }
        if (event.isRest) event
        else event.copy(notes = event.notes.map { note ->
            // A tied note's accidental is the one it continues
            speller.spell(event.staff, SheetTranspose.pitch(note.pitch, semitones), note.onsetMs, tied = event.tieStop)
        })
    }
    return SheetScore(title, newFifths, isMinor, divisions, measures, moved, endMs)
}

private class Speller(fifths: Int) {
    private val names = if (fifths >= 0) SHARP_NAMES else FLAT_NAMES
    private val key: Map<Char, Int>
    private val bar = HashMap<Triple<Int, Char, Int>, Int>()

    init {
        val order = if (fifths >= 0) SHARP_ORDER else SHARP_ORDER.reversed()
        val sign = if (fifths >= 0) 1 else -1
        val inKey = order.take(kotlin.math.abs(fifths))
        key = "CDEFGAB".associateWith { if (it in inKey) sign else 0 }
    }

    fun newBar() = bar.clear()

    fun spell(staff: Int, pitch: Int, onsetMs: Long, tied: Boolean): SheetNote {
        val (step, alter) = names[pitch % 12]
        val octave = pitch / 12 - 1
        val line = Triple(staff, step, octave)
        val current = bar[line] ?: key.getValue(step)
        bar[line] = alter
        return SheetNote(pitch, step, alter, octave, accidental = if (alter != current && !tied) alter else null, onsetMs = onsetMs)
    }

    private companion object {
        val SHARP_NAMES = listOf('C' to 0, 'C' to 1, 'D' to 0, 'D' to 1, 'E' to 0, 'F' to 0, 'F' to 1, 'G' to 0,
            'G' to 1, 'A' to 0, 'A' to 1, 'B' to 0)
        val FLAT_NAMES = listOf('C' to 0, 'D' to -1, 'D' to 0, 'E' to -1, 'E' to 0, 'F' to 0, 'G' to -1, 'G' to 0,
            'A' to -1, 'A' to 0, 'B' to -1, 'B' to 0)
        const val SHARP_ORDER = "FCGDAEB"
    }
}

/**
 * A Standard MIDI File moved [semitones]: every note but the drums' (channel 10, which sheet music leaves out) and
 * the key signature, byte for byte otherwise (no length changes). Null if the file isn't one this can walk.
 */
object MidiTranspose {
    private const val DRUM_CHANNEL = 9

    fun transpose(midi: ByteArray, semitones: Int): ByteArray? {
        if (semitones == 0) return midi
        val out = midi.copyOf()
        return try {
            if (String(out, 0, 4, Charsets.US_ASCII) != "MThd") return null
            var at = 8 + int32(out, 4)
            while (at + 8 <= out.size) {
                val length = int32(out, at + 4)
                val end = at + 8 + length
                if (length < 0 || end > out.size) return null
                if (String(out, at, 4, Charsets.US_ASCII) == "MTrk") track(out, at + 8, end, semitones) ?: return null
                at = end
            }
            out
        } catch (e: IndexOutOfBoundsException) {
            null
        }
    }

    private fun track(b: ByteArray, from: Int, end: Int, semitones: Int): Unit? {
        var at = from
        var running = 0
        while (at < end) {
            at = skipVlq(b, at)
            var status = b[at].toInt() and 0xFF
            if (status >= 0x80) at++ else status = running.takeIf { it != 0 } ?: return null
            when {
                status == 0xFF -> {
                    val type = b[at].toInt() and 0xFF
                    val (length, data) = vlq(b, at + 1)
                    // Key signature: sharps (signed), then minor
                    if (type == 0x59 && length >= 1) b[data] = SheetTranspose.fifths(b[data].toInt(), semitones).toByte()
                    at = data + length
                }
                status == 0xF0 || status == 0xF7 -> {
                    val (length, data) = vlq(b, at)
                    at = data + length
                }
                status >= 0xF0 -> return null
                else -> {
                    running = status
                    val kind = status and 0xF0
                    // Note off, note on, and key pressure name a key
                    if ((kind == 0x80 || kind == 0x90 || kind == 0xA0) && (status and 0x0F) != DRUM_CHANNEL) {
                        b[at] = SheetTranspose.pitch(b[at].toInt() and 0x7F, semitones).toByte()
                    }
                    at += if (kind == 0xC0 || kind == 0xD0) 1 else 2
                }
            }
        }
        return Unit
    }

    private fun int32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or
                ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

    /** A variable-length number at [at]: (its value, where what follows starts). */
    private fun vlq(b: ByteArray, at: Int): Pair<Int, Int> {
        var value = 0
        var i = at
        repeat(4) {
            val byte = b[i++].toInt() and 0xFF
            value = (value shl 7) or (byte and 0x7F)
            if (byte < 0x80) return value to i
        }
        throw IndexOutOfBoundsException("variable-length number")
    }

    private fun skipVlq(b: ByteArray, at: Int): Int = vlq(b, at).second
}
