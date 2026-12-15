package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt

/** A chord the user wrote: by pitch class, so it is spelled in whatever key the chart is shown in. */
data class EditedChord(val rootPc: Int, val quality: String, val bassPc: Int?)

/**
 * One chord edit, anchored to the song's own timeline, never to a change's index: at grid step [position] (on a beat)
 * of a chart with bars, or at [position] ms of one without. [chord] is what sounds from there; null removes the
 * change there (the chord before goes on). Made at [at]: of two edits at one place, the later stands. [revert] gives
 * the place back to the chart (an edit undone one by one): it changes nothing, but outlasts older edits there.
 */
data class ChordEdit(val position: Int, val chord: EditedChord?, val at: Long, val revert: Boolean = false)

/**
 * The user's chord edits of one song: an overlay on the server's changes, applied each time the chart is shown
 * ([apply]), so a chart made again keeps them (each finds its place again by position; one past the song's end is
 * moved to its last beat, and that is said). They change nothing but the chart: the MIDI, the falling notes and their
 * timing stay as they were, and a bar or chord is still found by the song's time. Moving a chord is two edits (removed
 * at one place, written at another); the editor to come makes them.
 */
class ChordEdits(
    val unitIsBars: Boolean,
    edits: Collection<ChordEdit>,
    /** Everything reset to the chart at this time: edits made before it, here or on another device, are gone. */
    val resetAt: Long = 0
) {
    val edits: List<ChordEdit> = edits.filter { it.at > resetAt }.sortedBy { it.position }

    fun isEmpty() = edits.none { !it.revert }

    /** Back to the chart's own chords, at [at]: kept and synced, so no device's older edits come back. */
    fun reset(at: Long) = ChordEdits(unitIsBars, emptyList(), maxOf(at, resetAt))

    /** The place [position] back to the chart, at [at]. */
    fun reverted(position: Int, at: Long) = with(ChordEdit(position, null, at, revert = true))

    /**
     * [previous] again (an undo or redo), at [at]: its edits made anew, and places edited here but not there given
     * back to the chart, so the result outlasts these edits on every device.
     */
    fun restored(previous: ChordEdits, at: Long): ChordEdits {
        val kept = previous.edits.map { it.copy(at = at) }
        val gone = edits.filter { e -> kept.none { it.position == e.position } }.map { ChordEdit(it.position, null, at, revert = true) }
        return ChordEdits(previous.unitIsBars, kept + gone, maxOf(resetAt, previous.resetAt).coerceAtMost(at - 1))
    }

    /** These edits with [edit] (replacing any at its place). */
    fun with(edit: ChordEdit) = ChordEdits(unitIsBars, edits.filter { it.position != edit.position } + edit, resetAt)

    /** Both devices' edits: at each place the later. */
    fun merge(other: ChordEdits): ChordEdits {
        if (other.unitIsBars != unitIsBars) return if (other.latest > latest) other else this
        return ChordEdits(unitIsBars, (edits + other.edits).groupBy { it.position }.values.map { same ->
            same.maxWith(compareBy<ChordEdit>({ it.at }, { it.revert }, { it.chord?.toString() ?: "" }))
        }, maxOf(resetAt, other.resetAt))
    }

    private val latest get() = maxOf(resetAt, edits.maxOfOrNull { it.at } ?: 0)

    /** What the chart shows with the edits: its changes, its chord table, and its [sections] and lines kept in step. */
    class Applied(val chart: ChordChart, val sections: List<ChartSection>, val moved: Boolean)

    /**
     * [chart] (of [score]) with these edits; [sections] are the sections shown (the user's or the chart's). A chart
     * without bars counts its sections and lines in changes: they keep their times, as changes come and go.
     */
    fun apply(chart: ChordChart, score: SheetScore, sections: List<ChartSection> = chart.sections): Applied {
        if (isEmpty() || unitIsBars != chart.metered) return Applied(chart, sections, moved = !isEmpty())
        val chords = chart.chords.toMutableList()
        val changes = chart.changes.toMutableList()
        var moved = false
        for (edit in edits) {
            if (edit.revert) continue
            val place = if (unitIsBars) {
                // Past the song's end (a shorter chart made since): to its last beat, and said
                if (edit.position > score.totalSteps - 1) moved = true
                snapToBeat(score, edit.position.coerceIn(0, score.totalSteps - 1))
            } else {
                val ms = edit.position.toLong().coerceIn(0, score.endMs)
                if (ms != edit.position.toLong()) moved = true
                ms.toInt()
            }
            val at = changes.indexOfFirst { if (unitIsBars) it.start == place else abs(it.ms - place) <= SAME_MS }
            if (edit.chord == null) {
                if (at >= 0) changes.removeAt(at)
                continue
            }
            val index = chordIndex(chords, chart, edit.chord)
            val change = if (unitIsBars) {
                ChartChange(score.measureAt(place.toFloat()), place, score.msAt(place.toFloat()), index)
            } else {
                val position = score.positionAt(place.toLong())
                ChartChange(score.measureAt(position), position.toInt(), place.toLong(), index)
            }
            if (at >= 0) changes[at] = change.copy(ms = if (unitIsBars) change.ms else changes[at].ms) else changes += change
        }
        changes.sortWith(compareBy({ it.start }, { it.ms }))
        if (unitIsBars) return Applied(ChordChart(chart.metered, chart.key, chart.relative, chart.tempo, chart.meter, chords, changes,
            chart.sections, chart.unitIsBars, chart.lines), sections, moved)
        val lines = byTime(chart.changes, changes, chart.lines, cover = true)
        val keptSections = if (chart.unitIsBars) sections else {
            val ranges = byTime(chart.changes, changes, sections.map { it.start until it.end }, cover = false)
            sections.zip(ranges).mapNotNull { (s, r) -> r?.let { s.copy(start = it.first, end = it.last + 1) } }
        }
        return Applied(ChordChart(chart.metered, chart.key, chart.relative, chart.tempo, chart.meter, chords, changes,
            chart.sections, chart.unitIsBars, lines.filterNotNull()), keptSections, moved)
    }

    fun toJson(): String {
        val array = JsonArray()
        for (e in edits) array.add(JsonObject().apply {
            addProperty("position", e.position)
            e.chord?.let { c ->
                addProperty("root_pc", c.rootPc)
                addProperty("quality", c.quality)
                c.bassPc?.let { addProperty("bass_pc", it) }
            }
            addProperty("at", e.at)
            if (e.revert) addProperty("revert", true)
        })
        return JsonObject().apply {
            addProperty("version", FORMAT)
            addProperty("unit", if (unitIsBars) "steps" else "ms")
            if (resetAt > 0) addProperty("reset_at", resetAt)
            add("edits", array)
        }.toString()
    }

    val version: String
        get() = MessageDigest.getInstance("SHA-256").digest(toJson().toByteArray(Charsets.UTF_8))
            .take(8).joinToString("") { "%02x".format(it) }

    override fun equals(other: Any?) = other is ChordEdits && other.toJson() == toJson()
    override fun hashCode() = toJson().hashCode()

    companion object {
        const val FORMAT = 1
        const val MAX_EDITS = 20_000
        /** Changes this close are one place, in a chart without bars (the server's times are to the millisecond). */
        private const val SAME_MS = 5L

        /** [position] (grid steps) moved to the nearest beat of its bar. */
        fun snapToBeat(score: SheetScore, position: Int): Int {
            val bar = score.measures[score.measureAt(position.toFloat())]
            var meter = 4 to 4
            for (m in score.measures) {
                m.time?.let { meter = it }
                if (m === bar) break
            }
            val beat = (score.divisions * 4 / meter.second).coerceAtLeast(1)
            val beats = ((bar.length + beat - 1) / beat).coerceAtLeast(1)
            return bar.start + ((position - bar.start) / beat.toFloat()).roundToInt().coerceIn(0, beats - 1) * beat
        }

        private fun chordIndex(chords: MutableList<ChartChord>, chart: ChordChart, edited: EditedChord): Int {
            val fifths = chart.key.fifths
            val chord = ChartChord(
                ChordSymbols.pitchName(edited.rootPc, fifths), edited.rootPc, edited.quality, simpleOf(edited.quality),
                edited.bassPc?.let { ChordSymbols.pitchName(it, fifths) }, edited.bassPc
            )
            val found = chords.indexOf(chord)
            if (found >= 0) return found
            chords += chord
            return chords.size - 1
        }

        private fun simpleOf(quality: String) = when {
            quality == "7" -> "7"
            quality.startsWith("m") && !quality.startsWith("maj") -> "m"
            else -> ""
        }

        /**
         * Ranges of [old] changes as ranges of [new] ones, by time: each from its first change's time to the next
         * range's. With [cover], the first reaches back to the start, so a chord added before it has a line.
         */
        private fun byTime(old: List<ChartChange>, new: List<ChartChange>, ranges: List<IntRange>, cover: Boolean): List<IntRange?> {
            if (ranges.isEmpty()) return emptyList()
            val starts = ranges.mapIndexed { i, r -> if (cover && i == 0) Long.MIN_VALUE else old[r.first].ms }
            return ranges.indices.map { i ->
                val from = starts[i]
                val until = if (i + 1 < ranges.size) starts[i + 1] else if (cover) Long.MAX_VALUE else old.getOrNull(ranges[i].last + 1)?.ms ?: Long.MAX_VALUE
                val first = new.indexOfFirst { it.ms >= from }
                if (first < 0) return@map null
                val end = new.indexOfFirst { it.ms >= until }.let { if (it < 0) new.size else it }
                if (end > first) first until end else null
            }
        }

        fun parse(json: String): ChordEdits? = try {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.get("version").asInt != FORMAT) null
            else {
                val edits = root.getAsJsonArray("edits").map { element ->
                    val e = element.asJsonObject
                    val quality = e.get("quality")?.asString
                    val chord = if (quality == null) null else EditedChord(
                        e.get("root_pc").asInt.also { require(it in 0..11) },
                        quality.also { require(it in ChordChart.QUALITIES) },
                        e.get("bass_pc")?.asInt?.also { require(it in 0..11) }
                    )
                    ChordEdit(e.get("position").asInt.also { require(it >= 0) }, chord, e.get("at").asLong, e.get("revert")?.asBoolean ?: false)
                }
                if (edits.size > MAX_EDITS || edits.map { it.position }.toSet().size != edits.size) null
                else ChordEdits(root.get("unit").asString == "steps", edits, root.get("reset_at")?.asLong ?: 0)
            }
        } catch (e: RuntimeException) {
            null
        } catch (e: StackOverflowError) {
            null
        }

        fun isNewer(json: String): Boolean =
            runCatching { JsonParser.parseString(json).asJsonObject.get("version").asInt > FORMAT }.getOrDefault(false)
    }
}

/** The user's chord edits as a song sidecar of their own kind, `chord-edits` ([UserSidecars]). */
fun chordEditSidecars(store: SongFileStore) = UserSidecars(
    store = store,
    kind = "chord-edits",
    parse = ChordEdits::parse,
    isNewer = ChordEdits::isNewer,
    merge = { ours, theirs -> ours.merge(theirs) },
    json = { it.toJson() },
    version = { it.version },
    updatedAt = { edits -> maxOf(edits.resetAt, edits.edits.maxOfOrNull { it.at } ?: 0) }
)
