package com.lumenchord.pianoweave.midi

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Which hand's notes of the open song are shown, played and waited for. */
enum class HandChoice {
    LEFT, BOTH, RIGHT;

    fun shows(note: MidiNoteEvent): Boolean = this == BOTH || note.isLeftHand == null || note.isLeftHand == (this == LEFT)
}

/** Whether both hands have notes here, so that one of them can be chosen. */
fun List<MidiNoteEvent>.haveHands(): Boolean = any { it.isLeftHand == true } && any { it.isLeftHand == false }

/**
 * Tells which hand plays each note of a piano song.
 *
 * A file of two tracks, one for each hand (the server's levels up to advanced, most piano files made by hand), says it
 * itself. A transcription is one track, and the full level's two are only a rough cut by pitch: there the hands are
 * found from how a pianist could play it. The song is read chord by chord; at each, every way to cut it (the lower
 * notes left, the upper right) is weighed: how far a hand must reach with the keys it still holds, how far and fast it
 * must move from where it was, and whether the hands would cross. The [BEAM] best readings so far are carried on, so a
 * later chord can still decide an earlier one. Its time grows with the notes only, however long the song.
 *
 * The weights were tuned on the server's levels, whose hands are known, and on textures from the piano's repertoire
 * (HandSplitterTest); a plain cut at middle C gets about a quarter of the same notes wrong.
 */
object HandSplitter {

    /** A track of the file: its name, and its first program (null: none given, a piano). */
    data class Track(val name: String, val program: Int?)

    /**
     * [song]'s notes, each with its hand; as they are where hands mean nothing: several instruments, or one hand's
     * notes only. [fileKnows] false: the file's own tracks are not to be trusted (the full level's).
     */
    fun withHands(song: MidiSong, fileKnows: Boolean = true): List<MidiNoteEvent> {
        val notes = song.notes
        if (notes.isEmpty() || notes.any { it.channel == DRUM_CHANNEL }) return notes
        val used = notes.mapTo(sortedSetOf()) { it.track }
        val tracks = used.map { it to (song.tracks.getOrNull(it) ?: Track("", null)) }
        // Several instruments have no two hands
        if (tracks.any { (_, track) -> (track.program ?: 0) !in PIANOS }) return notes
        if (used.size == 1 && notes.mapTo(HashSet()) { it.channel }.size > 2) return notes
        val leftTrack = if (fileKnows) leftOf(tracks, notes) else null
        val isLeft = if (leftTrack != null) BooleanArray(notes.size) { notes[it].track == leftTrack } else split(notes)
        val lefts = isLeft.count { it }
        // A melody alone, or a hand with hardly a note: there is nothing to choose
        if (min(lefts, notes.size - lefts) < max(1, notes.size / 50)) return notes
        return notes.mapIndexed { i, note -> note.copy(isLeftHand = isLeft[i]) }
    }

    /** The left hand's track of a file of two, or null if they are not two hands. */
    private fun leftOf(tracks: List<Pair<Int, Track>>, notes: List<MidiNoteEvent>): Int? {
        if (tracks.size != 2) return null
        val lefts = tracks.filter { LEFT_NAME.containsMatchIn(it.second.name) }
        val rights = tracks.filter { RIGHT_NAME.containsMatchIn(it.second.name) }
        if (lefts.size == 1 && rights.size == 1 && lefts[0].first != rights[0].first) return lefts[0].first
        // Unnamed: two staves of a piano, one clearly under the other
        fun median(track: Int) = notes.filter { it.track == track }.map { it.pitch }.sorted().let { it[it.size / 2] }
        val (a, b) = tracks.map { it.first }
        val apart = median(b) - median(a)
        return if (abs(apart) < STAVES_APART) null else if (apart > 0) a else b
    }

    private val LEFT_NAME = Regex("\\bleft\\b|\\bl\\.?h\\b", RegexOption.IGNORE_CASE)
    private val RIGHT_NAME = Regex("\\bright\\b|\\br\\.?h\\b", RegexOption.IGNORE_CASE)
    private val PIANOS = 0..7
    private const val STAVES_APART = 7

    /** A hand at some chord: about where it is, when it last played, and the keys it may still hold. */
    private class Hand(val center: Double, val lastMs: Long, val pitches: IntArray, val ends: LongArray) {
        fun holdingAfter(ms: Long): Hand {
            if (ends.all { it > ms }) return this
            val kept = ends.indices.filter { ends[it] > ms }
            return Hand(center, lastMs, IntArray(kept.size) { pitches[kept[it]] }, LongArray(kept.size) { ends[kept[it]] })
        }
    }

    /** The cut chosen at a chord (its lowest [lefts] notes are the left hand's), after [before]. */
    private class Cut(val lefts: Int, val before: Cut?)

    private class Reading(val cost: Double, val left: Hand, val right: Hand, val cut: Cut?)

    /** Whether each of [notes] (sorted by start) is the left hand's. */
    fun split(notes: List<MidiNoteEvent>): BooleanArray {
        val isLeft = BooleanArray(notes.size)
        if (notes.isEmpty()) return isLeft
        val chords = ArrayList<IntArray>()
        val none = IntArray(0)
        var readings = listOf(Reading(0.0, Hand(48.0, LONG_AGO, none, LongArray(0)), Hand(69.0, LONG_AGO, none, LongArray(0)), null))
        var from = 0
        while (from < notes.size) {
            val ms = notes[from].startMs
            var to = from
            while (to < notes.size && notes[to].startMs - ms <= CHORD_MS) to++
            val chord = (from until to).sortedBy { notes[it].pitch }.toIntArray()
            chords += chord
            val pitches = IntArray(chord.size) { notes[chord[it]].pitch }
            val ends = LongArray(chord.size) { notes[chord[it]].let { n -> n.startMs + n.durationMs } }
            val next = ArrayList<Reading>(readings.size * (chord.size + 1))
            for (reading in readings) {
                val left = reading.left.holdingAfter(ms + LEGATO_MS)
                val right = reading.right.holdingAfter(ms + LEGATO_MS)
                for (cut in 0..chord.size) {
                    var cost = reading.cost
                    if (cut > 0) cost += cost(left, right, pitches, 0, cut, ms, isLeft = true)
                    if (cut < chord.size) cost += cost(right, left, pitches, cut, chord.size, ms, isLeft = false)
                    next += Reading(
                        cost,
                        if (cut > 0) played(left, pitches, ends, 0, cut, ms) else left,
                        if (cut < chord.size) played(right, pitches, ends, cut, chord.size, ms) else right,
                        Cut(cut, reading.cut)
                    )
                }
            }
            next.sortBy { it.cost }
            // Costs only matter against each other: kept near zero, a song of hours loses no precision
            val best = next[0].cost
            readings = next.take(BEAM).map { Reading(it.cost - best, it.left, it.right, it.cut) }
            from = to
        }
        var cut = readings[0].cut
        for (chord in chords.asReversed()) {
            val chosen = cut ?: break
            for (i in 0 until chosen.lefts) isLeft[chord[i]] = true
            cut = chosen.before
        }
        return isLeft
    }

    /** What it costs [hand] to strike [pitches] [from] until [to] at [ms], while the [other] hand holds its keys. */
    private fun cost(hand: Hand, other: Hand, pitches: IntArray, from: Int, to: Int, ms: Long, isLeft: Boolean): Double {
        val low = pitches[from]
        val high = pitches[to - 1]
        var lowest = low
        var highest = high
        for (p in hand.pitches) {
            lowest = min(lowest, p)
            highest = max(highest, p)
        }
        val reach = highest - lowest
        var cost = 0.32 * max(0, reach - EASY_REACH) + 1.8 * max(0, reach - REACH)
        cost += 3.0 * max(0, to - from + hand.pitches.size - FINGERS)
        val away = abs(mean(pitches, from, to) - hand.center)
        val restMs = max(0L, ms - hand.lastMs).toDouble()
        cost += 0.057 * away / (1 + restMs / REST_MS) + 0.03 * max(0.0, away - 5) / (restMs / 1000 + 0.1)
        for (i in from until to) cost += 0.058 * max(0, if (isLeft) pitches[i] - MIDDLE else MIDDLE - pitches[i])
        // Holding a key and striking more beside it is what the free hand is there for
        if (hand.pitches.isNotEmpty() && other.pitches.isEmpty()) cost += 0.8
        for (p in other.pitches) if (if (isLeft) high >= p else low <= p) cost += 0.7
        return cost
    }

    private fun played(hand: Hand, pitches: IntArray, ends: LongArray, from: Int, to: Int, ms: Long): Hand {
        // A hand that rested is where it plays now; one in the middle of a phrase moves only part of the way
        val follow = 0.35 + 0.65 * min(1.0, max(0L, ms - hand.lastMs) / REST_MS)
        // A file whose notes hardly end can't fill the reading with held keys: the latest are kept
        val drop = max(0, hand.pitches.size - MOST_HELD)
        return Hand(
            hand.center + (mean(pitches, from, to) - hand.center) * follow, ms,
            hand.pitches.copyOfRange(drop, hand.pitches.size) + pitches.copyOfRange(from, to),
            hand.ends.copyOfRange(drop, hand.ends.size) + ends.copyOfRange(from, to)
        )
    }

    private fun mean(pitches: IntArray, from: Int, to: Int): Double {
        var sum = 0
        for (i in from until to) sum += pitches[i]
        return sum.toDouble() / (to - from)
    }

    /** Notes starting this close together are one chord. */
    private const val CHORD_MS = 35L
    /** A key held on this little into the next chord is only legato. */
    private const val LEGATO_MS = 60L
    private const val EASY_REACH = 7
    private const val REACH = 12
    private const val FINGERS = 5
    /** After about this long, where a hand was hardly matters. */
    private const val REST_MS = 1100.0
    private const val MIDDLE = 60
    private const val BEAM = 24
    private const val MOST_HELD = 16
    private const val LONG_AGO = -1_000_000_000L
}
