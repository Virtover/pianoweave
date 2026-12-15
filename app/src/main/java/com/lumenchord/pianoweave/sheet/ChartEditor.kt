package com.lumenchord.pianoweave.sheet

import kotlin.math.roundToInt

/**
 * A chord symbol as the user types it in the chord view (`F#m7/C#`, `Bbmaj7`, `D-7`, `Esus`): a root, one of the
 * chart's qualities ([ChordChart.QUALITIES]) under any of its usual spellings, and an optional slash bass. What they
 * type is what they see, so a chart shown moved [semitones] is moved back before keeping it (by pitch class: it is
 * spelled again in whatever key the chart is shown).
 */
object ChordInput {
    private val ROOT = Regex("^([A-Ga-g])([#♯b♭]?)")
    private val PCS = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)

    /** The qualities by every spelling accepted; spaces and brackets are dropped before looking up. */
    private val QUALITY = mapOf(
        "" to "", "maj" to "", "M" to "", "major" to "",
        "m" to "m", "min" to "m", "-" to "m", "mi" to "m", "minor" to "m",
        "7" to "7", "dom7" to "7",
        "maj7" to "maj7", "M7" to "maj7", "Δ" to "maj7", "Δ7" to "maj7", "ma7" to "maj7", "j7" to "maj7",
        "m7" to "m7", "min7" to "m7", "-7" to "m7", "mi7" to "m7",
        "sus" to "sus4", "sus4" to "sus4",
        "sus2" to "sus2",
        "dim" to "dim", "°" to "dim", "o" to "dim",
        "add9" to "add9", "add2" to "add9", "2" to "add9",
        "madd9" to "madd9", "madd2" to "madd9", "minadd9" to "madd9", "-add9" to "madd9"
    )

    /** [text] as a chord, or null when it isn't one the chart can write. */
    fun parse(text: String, semitones: Int = 0): EditedChord? {
        val clean = text.trim().replace(" ", "").replace("(", "").replace(")", "")
        if (clean.isEmpty() || clean.length > 16) return null
        val slash = clean.indexOf('/')
        val head = if (slash >= 0) clean.substring(0, slash) else clean
        val root = pitch(head) ?: return null
        val rest = head.substring(root.second)
        // Capitals as typed by habit ("Maj7", "MIN"), but a capital M alone before the rest means major ("M7")
        val majorM = rest.startsWith("M") && rest.getOrNull(1)?.lowercaseChar() !in setOf('a', 'i')
        val quality = QUALITY[rest] ?: QUALITY[rest.lowercase()]?.takeIf { !majorM } ?: return null
        val bass = if (slash < 0) null else {
            val b = pitch(clean.substring(slash + 1)) ?: return null
            if (b.second != clean.length - slash - 1) return null
            b.first
        }
        val shift = -semitones
        return EditedChord(Math.floorMod(root.first + shift, 12), quality, bass?.let { Math.floorMod(it + shift, 12) })
    }

    /** The pitch class at the start of [text] and the characters it took, or null. */
    private fun pitch(text: String): Pair<Int, Int>? {
        val m = ROOT.find(text) ?: return null
        val letter = m.groupValues[1][0].uppercaseChar()
        // A lone lowercase "b" is a flat only after a letter; "bb" (B flat) and "b" (B) are roots
        val accidental = when (m.groupValues[2]) { "#", "♯" -> 1; "b", "♭" -> -1; else -> 0 }
        return Math.floorMod(PCS.getValue(letter) + accidental, 12) to m.value.length
    }
}

/**
 * What the chord view's editor does to the user's sections ([SectionLayout]) of a chart with bars: each a new layout
 * made at [at], whose ranges then win over older ones on every device. Ranges stay in order, never overlapping, at
 * least one bar each; an operation that can't be done gives the layout back unchanged (the view offers only those that
 * can). A section whose bars change leaves its group of sections with the same chords (it no longer has them).
 */
object SectionEdits {
    private fun SectionLayout.newGroup() = (sections.maxOfOrNull { it.group } ?: -1) + 1

    /** [s] with new bars [start] to [end]: in a group of its own when it shared one, one pass unless the passes still divide. */
    private fun SectionLayout.reshaped(s: UserSection, start: Int, end: Int, group: Int): UserSection {
        val shared = sections.count { it.group == s.group } > 1
        val times = if ((end - start) % s.times == 0 && end - start >= s.times) s.times else 1
        return s.copy(start = start, end = end, group = if (shared) group else s.group, times = times)
    }

    /** Section [index] split before bar [bar]: the second part a new section, named by the user later. */
    fun split(layout: SectionLayout, index: Int, bar: Int, at: Long): SectionLayout {
        val s = layout.sections.getOrNull(index) ?: return layout
        if (bar <= s.start || bar >= s.end) return layout
        val first = layout.newGroup()
        val head = s.copy(end = bar, group = first, times = 1)
        val tail = UserSection(bar, s.end, "section", 0, first + 1, 1, "", at)
        return layout.withSections(layout.sections.toMutableList().apply { this[index] = head; add(index + 1, tail) }, at)
    }

    /** Section [index] and the next one (and any bars between them) as one, under the first's name. */
    fun mergeWithNext(layout: SectionLayout, index: Int, at: Long): SectionLayout {
        val s = layout.sections.getOrNull(index) ?: return layout
        val next = layout.sections.getOrNull(index + 1) ?: return layout
        val merged = s.copy(end = next.end, group = layout.newGroup(), times = 1)
        return layout.withSections(layout.sections.toMutableList().apply { this[index] = merged; removeAt(index + 1) }, at)
    }

    /** Section [index] taken away: its bars belong to no section until one is made over them again. */
    fun remove(layout: SectionLayout, index: Int, at: Long): SectionLayout {
        if (index !in layout.sections.indices) return layout
        return layout.withSections(layout.sections.toMutableList().apply { removeAt(index) }, at)
    }

    /** A new section over bars [start] to [end] (of [unitCount]), where no section is; cut to the free bars there. */
    fun add(layout: SectionLayout, start: Int, end: Int, at: Long): SectionLayout {
        if (start < 0 || end <= start || end > layout.unitCount) return layout
        if (layout.sections.any { start in it.start until it.end }) return layout
        val until = layout.sections.filter { it.start >= start }.minOfOrNull { it.start }?.let { minOf(it, end) } ?: end
        val section = UserSection(start, until, "section", 0, layout.newGroup(), 1, "", at)
        return layout.withSections(layout.sections + section, at)
    }

    /**
     * The first bar of section [index] moved [delta] bars ([start] true) or its end: into the section beside it, which
     * gives up (or takes) the bars, as long as each keeps one; into free bars, which it takes or leaves free.
     */
    fun moveEdge(layout: SectionLayout, index: Int, start: Boolean, delta: Int, at: Long): SectionLayout {
        val list = layout.sections.toMutableList()
        val s = list.getOrNull(index) ?: return layout
        val group = layout.newGroup()
        if (start) {
            val newStart = s.start + delta
            val prev = list.getOrNull(index - 1)
            if (newStart < 0 || newStart >= s.end) return layout
            if (prev != null) {
                if (newStart <= prev.start) return layout
                // Touching before, or reached now: the previous one ends where this starts
                if (prev.end == s.start || newStart < prev.end) list[index - 1] = layout.reshaped(prev, prev.start, newStart, group + 1)
            }
            list[index] = layout.reshaped(s, newStart, s.end, group)
        } else {
            val newEnd = s.end + delta
            val next = list.getOrNull(index + 1)
            if (newEnd <= s.start || newEnd > layout.unitCount) return layout
            if (next != null) {
                if (newEnd >= next.end) return layout
                if (next.start == s.end || newEnd > next.start) list[index + 1] = layout.reshaped(next, newEnd, next.end, group + 1)
            }
            list[index] = layout.reshaped(s, s.start, newEnd, group)
        }
        return layout.withSections(list, at)
    }

    /** Section [index] played [times] in a row (its bars every pass): one pass shown, "×n". Only where the passes divide its bars. */
    fun setTimes(layout: SectionLayout, index: Int, times: Int, at: Long): SectionLayout {
        val s = layout.sections.getOrNull(index) ?: return layout
        val length = s.end - s.start
        if (times !in 1..minOf(length, 999) || length % times != 0 || times == s.times) return layout
        return layout.withSections(layout.sections.toMutableList().apply { this[index] = s.copy(times = times) }, at)
    }

    /** The pass counts section [index] can take, in order: the divisors of its bar count (at most 16 passes). */
    fun timesChoices(layout: SectionLayout, index: Int): List<Int> {
        val s = layout.sections.getOrNull(index) ?: return emptyList()
        val length = s.end - s.start
        return (1..minOf(length, 16)).filter { length % it == 0 }
    }
}

/**
 * What the editor does to the user's chord edits ([ChordEdits]): written, removed, moved and given back, each anchored
 * by the song's own place (a beat's grid step, or ms without bars), so playback, seeking and transposition never see
 * them. Made at [at].
 */
object ChordEditing {
    fun base(edits: ChordEdits?, metered: Boolean) = edits ?: ChordEdits(metered, emptyList())

    /** [chord] sounding from [position]. */
    fun write(edits: ChordEdits?, metered: Boolean, position: Int, chord: EditedChord, at: Long) =
        base(edits, metered).with(ChordEdit(position, chord, at))

    /** No change at [position] any more: the chord before goes on. */
    fun remove(edits: ChordEdits?, metered: Boolean, position: Int, at: Long) =
        base(edits, metered).with(ChordEdit(position, null, at))

    /**
     * The change at [from] moved to [to] ([chord] what it names): gone from one place, written at the other. Where the
     * chart itself has no change at [from] ([chartHasFrom] false: the user's own chord moving on), the place is given
     * back rather than marked removed, so a chord moved there and back leaves nothing behind.
     */
    fun move(edits: ChordEdits?, metered: Boolean, from: Int, to: Int, chord: EditedChord, at: Long, chartHasFrom: Boolean = true): ChordEdits {
        if (from == to) return base(edits, metered)
        val left = if (chartHasFrom) ChordEdit(from, null, at) else ChordEdit(from, null, at, revert = true)
        return base(edits, metered).with(left).with(ChordEdit(to, chord, at))
    }

    /** [position] given back to the chart's own chord. */
    fun revert(edits: ChordEdits?, metered: Boolean, position: Int, at: Long) = base(edits, metered).reverted(position, at)

    /** Whether the user's edits change [position] (a place to give back). */
    fun isEdited(edits: ChordEdits?, position: Int) = edits?.edits?.any { it.position == position && !it.revert } == true

    /** The chord of [chart]'s table [index] as an edit writes it. */
    fun of(chord: ChartChord) = EditedChord(chord.rootPc, chord.quality, chord.bassPc)

    /**
     * The chords to offer for a key ([key], as shown): its six diatonic triads in order (I ii iii IV V vi of a major key;
     * i III iv v VI VII of a minor key, with V major), as typed text.
     */
    fun diatonic(key: ChartKey): List<String> {
        val steps = if (key.isMinor) listOf(0 to "m", 3 to "", 5 to "m", 7 to "", 8 to "", 10 to "")
            else listOf(0 to "", 2 to "m", 4 to "m", 5 to "", 7 to "", 9 to "m")
        return steps.map { (step, quality) -> ChordSymbols.pitchName(key.pc + step, key.fifths) + quality }
    }
}

/**
 * Editing a chart without bars (chords by time): its sections count the chart's own chord changes, while the user's
 * chords are kept by time, so the editor finds a section's units by time ([unitAt]); and a chord moves by the score's
 * beat grid, a beat at a time, between its neighbours ([moveTarget]).
 */
object UnmeteredEditing {
    /** The unit of [chart] (one of its own changes) at [ms]: the first change from there on (5 ms either way), or the count. */
    fun unitAt(chart: ChordChart, ms: Long): Int {
        val i = chart.changes.indexOfFirst { it.ms >= ms - 5 }
        return if (i < 0) chart.changes.size else i
    }

    /** Grid steps of the beat at grid step [step] of [score] (by the meter in force there). */
    fun beatSteps(score: SheetScore, step: Int): Int {
        val bar = score.measures[score.measureAt(step.toFloat())]
        var meter = 4 to 4
        for (m in score.measures) {
            m.time?.let { meter = it }
            if (m === bar) break
        }
        return (score.divisions * 4 / meter.second).coerceAtLeast(1)
    }

    /** The beat of [score]'s grid after (or, [later] false, before) [ms]: strictly, snapped to a beat; null past either end. */
    fun nextBeat(score: SheetScore, ms: Long, later: Boolean): Long? {
        val position = score.positionAt(ms)
        val near = ChordEdits.snapToBeat(score, position.roundToInt().coerceIn(0, score.totalSteps - 1))
        var step = near
        // From the nearest beat, on until the time is past [ms] that way
        repeat(3) {
            val at = score.msAt(step.toFloat())
            if (if (later) at > ms + 5 else at < ms - 5) return at.takeIf { step in 0 until score.totalSteps }
            step += if (later) beatSteps(score, step) else -beatSteps(score, (step - 1).coerceAtLeast(0))
            if (step < 0 || step >= score.totalSteps) return null
        }
        return null
    }

    /**
     * Where change [index] of [changes] (the chart as shown, in order of time) moves [beats] beats along [score]'s
     * grid: a time strictly between the changes before and after it, or null where there is no beat between.
     */
    fun moveTarget(score: SheetScore, changes: List<ChartChange>, index: Int, beats: Int): Long? {
        var ms = changes.getOrNull(index)?.ms ?: return null
        repeat(kotlin.math.abs(beats)) { ms = nextBeat(score, ms, beats > 0) ?: return null }
        val before = changes.getOrNull(index - 1)?.ms ?: Long.MIN_VALUE
        val after = changes.getOrNull(index + 1)?.ms ?: Long.MAX_VALUE
        return ms.takeIf { it > before + 5 && it < after - 5 && it <= score.endMs }
    }
}
