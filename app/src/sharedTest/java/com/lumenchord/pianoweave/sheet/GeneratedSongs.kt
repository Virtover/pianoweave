package com.lumenchord.pianoweave.sheet

import kotlin.random.Random

/**
 * Made-up songs of every kind the charts must cope with, the same for a seed: their [Words] and [Music]. Every sung word is
 * its own (`la12b`), so a test can tell one lost, written twice or out of order. Used on the JVM and on a device.
 */
object GeneratedSongs {
    enum class Words { NONE, ONE, CHORUS, GAPS, START, END, FULL, DENSE, LONG_LINES, NO_ENDS, BAD_TIMES, SCRIPTS }
    enum class Music { STEADY, FREE, ODD_METRES, TINY, HUGE, ONE_CHORD, BUSY, LONG_NAMES, NO_SECTIONS, MANY_SECTIONS,
        THREE_FOUR, TWO_FOUR, SIX_EIGHT, TWELVE_EIGHT, FIVE_FOUR, SEVEN_EIGHT;

        /** The metre of the whole song, for those that are in one other than 4/4. */
        val meter: Pair<Int, Int>? get() = when (this) {
            THREE_FOUR -> 3 to 4; TWO_FOUR -> 2 to 4; SIX_EIGHT -> 6 to 8; TWELVE_EIGHT -> 12 to 8; FIVE_FOUR -> 5 to 4; SEVEN_EIGHT -> 7 to 8
            else -> null
        }
    }

    class Song(val name: String, val score: SheetScore, val chart: ChordChart, val lyrics: List<LyricLine>) {
        val layout by lazy { ChordChartLayout(score, chart, chart.sections, lyrics) }
    }

    /** [song] with notes to its bars: a tune of eighths and quarters over a slow bass, now and then at the piano's ends, with rests. */
    fun withNotes(song: Song, seed: Int): SheetScore {
        val random = Random(seed)
        val events = ArrayList<SheetEvent>()
        for ((index, m) in song.score.measures.withIndex()) for (staff in 1..2) {
            var at = 0
            val isExtreme = random.nextInt(6) == 0
            while (at < m.length) {
                val length = (if (staff == 2) listOf(8, 4) else listOf(1, 2, 2, 4, 4, 8)).filter { it <= m.length - at }.ifEmpty { listOf(1) }.random(random)
                val center = if (staff == 1) (if (isExtreme) 100 else 72) else (if (isExtreme) 26 else 48)
                val notes = if (random.nextInt(7) == 0) emptyList() else (0..random.nextInt(3)).map { (center + random.nextInt(-5, 6) + it * 4).coerceIn(21, 108) }.distinct().sorted().map(::spelled)
                val value = when (length) { 1 -> NoteValue.SIXTEENTH; 2 -> NoteValue.EIGHTH; 4 -> NoteValue.QUARTER; else -> NoteValue.HALF }
                events += SheetEvent(staff, index, m.start + at, length, value, 0, m.timeMs + at * BEAT_MS / QUARTER, notes, false, false, false)
                at += length
            }
        }
        return SheetScore(song.name, 0, false, QUARTER, song.score.measures, events, song.score.endMs)
    }

    private fun spelled(pitch: Int): SheetNote {
        val step = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)[pitch % 12]
        val alter = if (pitch % 12 in listOf(1, 3, 6, 8, 10)) 1 else 0
        return SheetNote(pitch, "CDEFGAB"[step], alter, pitch / 12 - 1, alter.takeIf { it != 0 }, 0)
    }

    private const val QUARTER = 4
    private const val BEAT_MS = 500L
    private val ROOTS = listOf("C" to 0, "C#" to 1, "D" to 2, "Eb" to 3, "E" to 4, "F" to 5, "F#" to 6, "G" to 7, "Ab" to 8, "A" to 9, "Bb" to 10, "B" to 11)
    private val SCRIPTS = listOf("Zażółć gęślą jaźń", "Расцветали яблони и груши", "לילה טוב לכולם", "مرحبا بالعالم يا صديقي", "桜の花が咲いている春の日に", "사랑해요 오늘도 내일도", "Ω αγάπη μου 🎹🎶", "नमस्ते दुनिया",
        "ขอให้มีความสุขในวันเกิดของคุณและตลอดไปนะครับเพื่อนรักของฉัน", "La" + "la".repeat(60))

    fun song(words: Words, music: Music, seed: Int): Song {
        val random = Random(seed * 1_000 + words.ordinal * 31 + music.ordinal)
        val bars = when (music) { Music.TINY -> random.nextInt(1, 4); Music.HUGE -> 400; else -> random.nextInt(16, 90) }
        // Bars of four beats, or of two to seven that change on the way
        val measures = ArrayList<SheetMeasure>()
        var at = 0
        val usual = music.meter ?: (4 to 4)
        var meter = usual
        for (b in 0 until bars) {
            val next = if (music == Music.ODD_METRES && random.nextInt(5) == 0) listOf(7 to 8, 5 to 4, 3 to 4, 6 to 8, 12 to 8, 2 to 4).random(random) else meter
            val length = next.first * QUARTER * 4 / next.second
            measures += SheetMeasure(b + 1, at, length, at * BEAT_MS / QUARTER, next.takeIf { b == 0 || next != meter })
            meter = next
            at += length
        }
        val endMs = at * BEAT_MS / QUARTER
        val qualities = if (music == Music.LONG_NAMES) listOf("maj7#11" to "", "m7b5" to "dim", "13sus4" to "", "7#9b13" to "", "mmaj7" to "m") else listOf("" to "", "m" to "m", "7" to "", "maj7" to "", "m7" to "m")
        val chords = (if (music == Music.ONE_CHORD) ROOTS.take(1) else ROOTS.shuffled(random).take(8)).mapIndexed { i, (root, pc) ->
            val (quality, simple) = if (music == Music.ONE_CHORD) "" to "" else qualities.random(random)
            val bass = ROOTS[(pc + 7) % 12].takeIf { music == Music.LONG_NAMES && i % 2 == 0 }
            ChartChord(root, pc, quality, simple, bass?.first, bass?.second)
        }
        val changes = ArrayList<ChartChange>()
        for (m in measures) {
            // On the metre's own beats; where it changes on the way, on quarters, so between beats too
            val beats = music.meter?.let { of -> Meters.starts(Meters.groups(of)).map { it * QUARTER * 4 / of.second } } ?: (0 until (m.length / QUARTER).coerceAtLeast(1)).map { it * QUARTER }
            for ((beat, step) in beats.withIndex()) {
                val isOn = changes.isEmpty() || if (music == Music.ONE_CHORD) false else if (music == Music.BUSY) random.nextInt(5) > 0 else if (beat == 0) random.nextInt(4) > 0 else random.nextInt(7) == 0
                if (!isOn) continue
                val chord = if (music != Music.ONE_CHORD && random.nextInt(40) == 0) null else chords.indices.random(random)
                if (changes.lastOrNull()?.chord == chord && changes.isNotEmpty()) continue
                changes += ChartChange(m.number - 1, m.start + step, m.timeMs + step * BEAT_MS / QUARTER, chord)
            }
        }
        val metered = music != Music.FREE
        val units = if (metered) bars else changes.size
        val sections = if (music == Music.NO_SECTIONS) emptyList() else sections(units, if (music == Music.MANY_SECTIONS) 1..4 else if (metered) 4..16 else 6..20, random)
        val chart = ChordChart(metered, ChartKey("C", 0, false, 0), null, if (metered) ChartTempo(120, 118, 122, true) else null, if (metered) usual else null, chords, changes, sections, unitIsBars = metered)
        val score = SheetScore("Generated", 0, false, QUARTER, measures, emptyList(), endMs)
        fun msOf(unit: Int) = if (metered) measures.getOrNull(unit)?.timeMs ?: endMs else changes.getOrNull(unit)?.ms ?: endMs
        val choruses = sections.filter { it.name == "chorus" }.map { msOf(it.start)..msOf(it.end) }
        return Song("$words $music $seed", score, chart, SongLyrics("captions", true, "en", lyrics(words, endMs, choruses, random)).lines)
    }

    /** Sections side by side from a few bars in, some back again and some played twice in a row. */
    private fun sections(units: Int, lengths: IntRange, random: Random): List<ChartSection> {
        val out = ArrayList<ChartSection>()
        val names = listOf("verse", "chorus", "bridge", "interlude")
        var at = 0
        while (at < units) {
            val group = random.nextInt(names.size)
            val before = out.indexOfFirst { it.group == group && it.repeatOf == null }
            val twice = before < 0 && random.nextInt(6) == 0
            val length = (if (before >= 0) out[before].end - out[before].start else lengths.random(random) * if (twice) 2 else 1).coerceAtMost(units - at)
            val repeats = before.takeIf { it >= 0 && length == out[it].end - out[it].start && out[it].times == 1 }
            out += ChartSection(names[group], out.count { it.group == group } + 1, group, at, at + length, repeats, null, if (twice && length % 2 == 0) 2 else 1)
            at += length
        }
        return out
    }

    private fun lyrics(words: Words, endMs: Long, choruses: List<LongRange>, random: Random): List<LyricLine> {
        fun text(i: Int, count: Int) = (0 until count).joinToString(" ") { "la$i" + ('a' + it % 26) + if (it >= 26) "${it / 26}" else "" }
        fun lines(from: Long, to: Long, every: Long, count: IntRange, ends: Boolean = true): List<LyricLine> =
            generateSequence(from) { it + every + random.nextLong(every / 2) }.takeWhile { it < to - 400 }.toList().map { LyricLine(it, " ", if (ends) minOf(it + every * 9 / 10, to) else null) }
                .map { it.copy(text = "${count.random(random)}") }
        val raw = when (words) {
            Words.NONE -> emptyList()
            Words.ONE -> listOf(LyricLine(endMs / 2, "4", endMs / 2 + 2_000))
            Words.CHORUS -> choruses.flatMap { lines(it.first, it.last, 3_600, 3..7) }
            Words.GAPS -> lines(endMs / 8, endMs / 4, 3_600, 3..7) + lines(endMs * 3 / 4, endMs * 7 / 8, 3_600, 3..7)
            Words.START -> lines(0, minOf(12_000, endMs), 3_600, 3..7)
            Words.END -> lines(maxOf(0, endMs - 12_000), endMs, 3_600, 3..7)
            Words.FULL -> lines(1_900, endMs, 3_600, 3..8)
            Words.DENSE -> lines(0, endMs, 900, 6..12)
            Words.LONG_LINES -> lines(0, endMs, 7_000, 24..32)
            Words.NO_ENDS -> lines(500, endMs, 5_000, 1..8, ends = false)
            // Overlapping, several at one moment, in no order, past the end, ending before they start
            Words.BAD_TIMES -> lines(0, endMs, 2_500, 2..8).flatMap { l -> listOf(l, l.copy(startMs = l.startMs + random.nextLong(3), endMs = l.startMs + 9_000)) }
                .map { if (random.nextInt(6) == 0) it.copy(endMs = it.startMs - 500) else it }.shuffled(random) + LyricLine(endMs + 5_000, "3", endMs + 6_000)
            Words.SCRIPTS -> lines(0, endMs, 3_600, 1..3)
        }
        return raw.mapIndexed { i, l -> l.copy(text = if (words == Words.SCRIPTS) SCRIPTS[i % SCRIPTS.size] + " " + text(i, 1) else text(i, l.text.toInt())) }
    }
}
