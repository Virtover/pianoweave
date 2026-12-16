package com.lumenchord.pianoweave.sheet

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A song's words on its sheet music: each at a place of the [SheetScore]'s grid where something is played, or at a
 * beat. A lyric line says only when it starts (and mostly ends), so a word's time is an estimate, by its syllables
 * ([estimate]); where the tune is in the score and its notes are about as many as the syllables, the words are laid on
 * the tune's notes in order ([onNotes]), else on the eighths nearest their times, and nothing is claimed ([isMatched]).
 * Pure arithmetic, without the widths of the words; the same for the screen and the PDF. Transposing changes nothing.
 */
class SheetLyrics private constructor(
    val words: List<Word>,
    /** Nearly every line found its notes; otherwise the words may not line up exactly, and the app says so. */
    val isMatched: Boolean
) {
    /** [text] (several words, where there are more words than places) from grid step [position] on. */
    data class Word(val text: String, val position: Int)

    companion object {
        /** The usual pace: a line without an end of its own lasts this long a syllable, one with an end no longer than [SLOWEST_MS]. */
        private const val SYLLABLE_MS = 380L
        private const val SLOWEST_MS = 1_200L
        /** Of all lines, how many must have found their notes. */
        private const val MATCHED = 0.9

        fun of(score: SheetScore, lyrics: List<LyricLine>): SheetLyrics {
            val melody = melody(score)
            val words = ArrayList<Word>()
            var lines = 0
            var matched = 0
            for ((i, line) in lyrics.withIndex()) {
                val texts = line.text.split(' ').filter { it.isNotBlank() }
                if (texts.isEmpty() || line.startMs >= score.endMs) continue
                lines++
                val syllables = texts.map { Songbook.syllables(it).size.coerceAtLeast(1) }
                val times = estimate(line, syllables, lyrics.getOrNull(i + 1)?.startMs)
                val notes = onNotes(score, melody, times, syllables)
                if (notes != null) matched++
                val places = notes ?: onBeats(score, times)
                for ((k, text) in texts.withIndex()) {
                    val last = words.lastOrNull()
                    // More words than places: together, from the first one's
                    if (last != null && places[k] <= last.position) words[words.size - 1] = last.copy(text = last.text + " " + text)
                    else words += Word(text, places[k])
                }
            }
            return SheetLyrics(words, lines > 0 && matched >= lines * MATCHED)
        }

        /** When each word starts, and, last, when the line ends: the line's time shared by syllables, its last word held a little. */
        internal fun estimate(line: LyricLine, syllables: List<Int>, nextMs: Long?): LongArray {
            val total = syllables.sum() + 0.5
            val longest = line.startMs + (total * if (line.endMs != null) SLOWEST_MS else SYLLABLE_MS).toLong()
            val end = minOf(longest, line.endMs ?: Long.MAX_VALUE, nextMs ?: Long.MAX_VALUE).coerceAtLeast(line.startMs + 1)
            val out = LongArray(syllables.size + 1)
            var sung = 0
            for (i in syllables.indices) {
                out[i] = line.startMs + ((end - line.startMs) * sung / total).toLong()
                sung += syllables[i]
            }
            out[syllables.size] = end
            return out
        }

        /** The grid steps where the tune may strike a note: the treble's, without held ones and accompaniment far below its neighbours. */
        internal fun melody(score: SheetScore): IntArray {
            val top = score.events.filter { it.staff == 1 && !it.isRest && !it.tieStop }
                .map { e -> e.start to e.notes.maxOf { it.pitch } }.sortedBy { it.first }
            return top.filterIndexed { i, (_, pitch) ->
                val around = listOfNotNull(top.getOrNull(i - 1)?.second, top.getOrNull(i + 1)?.second)
                around.size < 2 || around.any { it - pitch <= ACCOMPANIMENT }
            }.map { it.first }.distinct().toIntArray()
        }

        /** Semitones under the notes on both sides: no note of the tune. */
        private const val ACCOMPANIMENT = 7

        /**
         * The words on notes of the [melody], in order, one to a note: near their [times], and as many notes on as the
         * word before has syllables. Null where the tune can't be the line's: notes and syllables far from as many, or the
         * words more than a beat from their times.
         */
        internal fun onNotes(score: SheetScore, melody: IntArray, times: LongArray, syllables: List<Int>): IntArray? {
            val beat = score.divisions.toFloat()
            val at = FloatArray(times.size) { score.positionAt(times[it]) }
            val from = at.first()
            val until = at.last()
            val sung = melody.count { it >= from - beat / 4 && it < until }
            if (sung < syllables.sum() * 0.6 || sung > syllables.sum() * 1.6) return null
            val near = melody.filter { it >= from - beat && it <= until + beat / 2 }
            val words = syllables.size
            if (near.size < words) return null
            val cost = Array(words) { FloatArray(near.size) { Float.MAX_VALUE } }
            val back = Array(words) { IntArray(near.size) { -1 } }
            for (w in 0 until words) for (n in w until near.size) {
                val off = abs(near[n] - at[w]) / beat * if (w == 0) 1.5f else 1f
                if (w == 0) { cost[0][n] = off; continue }
                for (p in w - 1 until n) {
                    val c = cost[w - 1][p]
                    if (c == Float.MAX_VALUE) continue
                    val all = c + off + abs((n - p) - syllables[w - 1]) * 0.5f
                    if (all < cost[w][n]) { cost[w][n] = all; back[w][n] = p }
                }
            }
            val out = IntArray(words)
            var n = cost[words - 1].indices.minBy { cost[words - 1][it] }
            for (w in words - 1 downTo 0) { out[w] = near[n]; n = back[w][n] }
            val off = FloatArray(words) { abs(out[it] - at[it]) / beat }
            return out.takeIf { off.count { it <= 1f } >= words * 0.9 && off.average() <= 0.6 }
        }

        /** The eighths nearest the words' [times]. */
        internal fun onBeats(score: SheetScore, times: LongArray): IntArray {
            val eighth = (score.divisions / 2).coerceAtLeast(1)
            return IntArray(times.size - 1) { i ->
                val position = score.positionAt(times[i])
                // From the bar's start: a bar of an odd length doesn't move the beats after it
                val start = score.measures[score.measureAt(position)].start
                (start + ((position - start) / eighth).roundToInt() * eighth).coerceAtMost(score.totalSteps - 1)
            }
        }
    }
}

/** A song's words with their widths in pixels at [size] (a share of it where a line is too full), for [SheetLayout]. */
class MeasuredLyrics(val lyrics: SheetLyrics, val widths: FloatArray) {
    companion object {
        /** The words' type size, and a line of them, in staff spaces. */
        const val SIZE = 1.75f
        const val LINE = 2.3f
    }
}
