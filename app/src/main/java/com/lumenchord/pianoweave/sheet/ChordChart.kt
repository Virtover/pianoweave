package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.roundToLong

/** A key as the chart names it: [tonic] spelled (`F#`), [pc] its pitch class, [fifths] its signature. */
data class ChartKey(val tonic: String, val pc: Int, val isMinor: Boolean, val fifths: Int)

/** A chord of the chart's table: [quality] as the server writes it (`""`, `m`, `maj7`…), [simple] a beginner's. */
data class ChartChord(
    val root: String,
    val rootPc: Int,
    val quality: String,
    val simple: String,
    val bass: String?,
    val bassPc: Int?
)

/** Where the chord changes: in bar [measure] at grid step [start], [ms] into the song; [chord] null for none. */
data class ChartChange(val measure: Int, val start: Int, val ms: Long, val chord: Int?)

/**
 * A run of the chart's units ([start] to [end], excluded): bars, or, in a chart without bars, chord changes
 * ([ChordChart.unitIsBars]). The server's guessed [name] ([ChordChart.SECTION_NAMES]) and [number] (0 for a name that
 * comes once); sections of one [group] have the same chords; [repeatOf] is the index of its group's first section, for
 * a chart that writes the repeat by name; [key] its own key, when clearly another. [times] is how often it is played
 * in a row (the server folds repeats into one: "Bridge ×2"), its units then being every pass. [label] is the user's
 * name for it ([SectionLayout]), shown instead of the guess.
 */
data class ChartSection(
    val name: String,
    val number: Int,
    val group: Int,
    val start: Int,
    val end: Int,
    val repeatOf: Int?,
    val key: ChartKey?,
    val times: Int = 1,
    val label: String? = null
) {
    /** The units of one pass, when the passes divide them evenly; all of them otherwise. */
    val passLength: Int get() = if (times > 1 && (end - start) % times == 0) (end - start) / times else end - start
}

/** The beat's speed: [bpm] the median, [min] and [max] most beats' range; [steady] when those are close. */
data class ChartTempo(val bpm: Int, val min: Int, val max: Int, val steady: Boolean)

/**
 * A song's chord chart, as the server made it with its sheet music (`chart` in the score's JSON). Not [metered]: the
 * bars don't follow the music (no tempo map), so chords go by time and there are no [tempo], [meter] or [sections].
 */
class ChordChart(
    val metered: Boolean,
    val key: ChartKey,
    val relative: ChartKey?,
    val tempo: ChartTempo?,
    val meter: Pair<Int, Int>?,
    val chords: List<ChartChord>,
    /** In order of time. */
    val changes: List<ChartChange>,
    /** In order, none overlapping, in [unitIsBars] units. */
    val sections: List<ChartSection>,
    /** Sections count bars (metered), or chord changes (`section_unit: changes`, a chart without bars). */
    val unitIsBars: Boolean = metered,
    /** Not metered: the chord lines a chord sheet writes, as ranges of [changes] (end excluded); empty if not sent. */
    val lines: List<IntRange> = emptyList()
) {
    companion object {
        /** The names the server guesses; anything else is shown as a plain "Section". */
        val SECTION_NAMES = setOf("intro", "verse", "pre_chorus", "chorus", "bridge", "interlude", "outro", "section")
        val QUALITIES = setOf("", "m", "7", "maj7", "m7", "sus4", "sus2", "dim", "add9", "madd9")
    }
}

/**
 * Reads the `chart` of the server's sheet music JSON. Never throws: a chart that is absent or broken is null, and
 * the sheet music is drawn anyway; parts of it that are damaged (a section past the bars, a change naming no chord)
 * are left out, so a chart is always safe to lay out and draw.
 */
object ChordChartParser {
    const val MAX_CHORDS = 2_000
    const val MAX_CHANGES = 50_000
    const val MAX_SECTIONS = 3_000
    private const val MAX_SECONDS = 10_000_000.0
    private val PITCH_NAME = Regex("[A-G](#|b)?")

    /** The chart of a whole score answer, as its own JSON text (what the store keeps, with its `revision`), or null when it has none. */
    fun extract(scoreJson: String): String? = try {
        val root = JsonParser.parseString(scoreJson)
        val score = root.takeIf { it.isJsonObject }?.asJsonObject
        val chart = score?.get("chart")?.takeIf { it.isJsonObject }?.asJsonObject
        Revisions.read(score?.get("revisions"))?.let { chart?.addProperty("revision", it.chart) }
        chart?.toString()
    } catch (e: Exception) {
        null
    } catch (e: StackOverflowError) {
        null
    }

    /** The revision a chart kept says it is of; 1 for one from before the server told them. */
    fun revisionOf(json: String): Int = runCatching { JsonParser.parseString(json).asJsonObject.int("revision", 1..1_000_000) }.getOrNull() ?: 1

    /** [json], a chart, for a score of [measureCount] bars; null if it isn't one. */
    fun parse(json: String, measureCount: Int = Int.MAX_VALUE): ChordChart? = try {
        val root = JsonParser.parseString(json)
        if (root.isJsonObject) read(root.asJsonObject, measureCount) else null
    } catch (e: Exception) {
        null
    } catch (e: StackOverflowError) {
        null
    }

    private fun read(root: JsonObject, measureCount: Int): ChordChart? {
        val keyObject = root.obj("key") ?: return null
        val key = readKey(keyObject) ?: return null
        val relative = keyObject.obj("relative")?.let { readKey(it) }
        val chordArray = root.array("chords") ?: return null
        val changeArray = root.array("changes") ?: return null
        if (chordArray.size() > MAX_CHORDS || changeArray.size() > MAX_CHANGES) return null
        val chords = chordArray.map { readChord(it) ?: return null }
        val raw = changeArray.mapNotNull { element ->
            val c = element.asObject() ?: return@mapNotNull null
            val measure = c.int("measure")?.takeIf { it in 0 until measureCount } ?: return@mapNotNull null
            val start = c.int("start")?.takeIf { it >= 0 } ?: return@mapNotNull null
            val ms = c.ms("seconds") ?: return@mapNotNull null
            val chord = c.get("chord")
            val index = if (chord == null || chord.isJsonNull) null
                else c.int("chord")?.takeIf { it in chords.indices } ?: return@mapNotNull null
            ChartChange(measure, start, ms, index)
        }
        val changes = raw.sortedWith(compareBy({ it.start }, { it.ms }))
        val metered = root.get("metered")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean ?: false
        val tempo = if (!metered) null else root.obj("tempo")?.let { t ->
            val bpm = t.int("bpm", 1..999) ?: return@let null
            ChartTempo(bpm, t.int("min", 1..999) ?: bpm, t.int("max", 1..999) ?: bpm, t.bool("steady") ?: true)
        }
        val meter = if (!metered) null else root.array("meter")?.takeIf { it.size() == 2 }?.let { pair ->
            val beats = pair[0].intOrNull()?.takeIf { it in 1..64 }
            val beatType = pair[1].intOrNull()?.takeIf { it in listOf(1, 2, 4, 8, 16) }
            if (beats != null && beatType != null) beats to beatType else null
        }
        if (metered) return ChordChart(metered, key, relative, tempo, meter, chords, changes, readSections(root, measureCount))
        // Without bars, sections and lines count changes, as sent: only while every change was kept and in order
        val intact = raw.size == changeArray.size() && raw == changes
        val byChanges = intact && root.get("section_unit")?.takeIf { it.isJsonPrimitive }?.asString == "changes"
        val lines = if (!byChanges) emptyList() else root.array("lines")?.takeIf { it.size() <= MAX_CHANGES }?.mapNotNull { element ->
            val pair = element.takeIf { it.isJsonArray }?.asJsonArray?.takeIf { it.size() == 2 } ?: return@mapNotNull null
            val start = pair[0].intOrNull() ?: return@mapNotNull null
            val end = pair[1].intOrNull() ?: return@mapNotNull null
            if (start in 0 until end && end <= changes.size) start until end else null
        }?.let { lines -> if (lines.zipWithNext().all { (a, b) -> a.last < b.first }) lines else emptyList() }.orEmpty()
        return ChordChart(metered, key, relative, null, null, chords, changes,
            if (byChanges) readSections(root, changes.size) else emptyList(), unitIsBars = false, lines = lines)
    }

    private fun readSections(root: JsonObject, measureCount: Int): List<ChartSection> {
        val array = root.array("sections") ?: return emptyList()
        if (array.size() > MAX_SECTIONS) return emptyList()
        val sections = ArrayList<ChartSection>()
        // Indices as the server sent them, to the ones kept: a repeat names its group's first by the server's index
        val kept = HashMap<Int, Int>()
        for ((index, element) in array.withIndex()) {
            val s = element.asObject() ?: continue
            val start = s.int("start") ?: continue
            val end = s.int("end") ?: continue
            if (start < 0 || end <= start || end > measureCount) continue
            // In order and never overlapping: a bar belongs to one section
            if (sections.isNotEmpty() && start < sections.last().end) continue
            val group = s.int("group")?.takeIf { it >= 0 } ?: continue
            val name = s.string("name")?.takeIf { it in ChordChart.SECTION_NAMES } ?: "section"
            val repeatOf = s.int("repeat_of")?.let { kept[it] }?.takeIf { sections[it].group == group }
            kept[index] = sections.size
            sections += ChartSection(name, s.int("number", 0..9_999) ?: 0, group, start, end, repeatOf, s.obj("key")?.let { readKey(it) },
                times = s.int("times", 1..999) ?: 1)
        }
        return sections
    }

    private fun readKey(k: JsonObject): ChartKey? {
        val tonic = k.string("tonic")?.takeIf { PITCH_NAME.matches(it) } ?: return null
        val pc = k.int("pc", 0..11) ?: return null
        val mode = k.string("mode")?.takeIf { it == "major" || it == "minor" } ?: return null
        val fifths = k.int("fifths", -7..7) ?: return null
        return ChartKey(tonic, pc, mode == "minor", fifths)
    }

    private fun readChord(element: JsonElement): ChartChord? {
        val c = element.asObject() ?: return null
        val root = c.string("root")?.takeIf { PITCH_NAME.matches(it) } ?: return null
        val rootPc = c.int("root_pc", 0..11) ?: return null
        val quality = c.string("quality")?.takeIf { it in ChordChart.QUALITIES } ?: return null
        val simple = c.string("simple")?.takeIf { it == "" || it == "m" || it == "7" } ?: if (quality.startsWith("m") && !quality.startsWith("maj")) "m" else ""
        val bass = c.string("bass")?.takeIf { PITCH_NAME.matches(it) }
        val bassPc = c.int("bass_pc", 0..11)
        return if (bass != null && bassPc != null) ChartChord(root, rootPc, quality, simple, bass, bassPc)
        else ChartChord(root, rootPc, quality, simple, null, null)
    }

    private fun JsonElement.asObject(): JsonObject? = if (isJsonObject) asJsonObject else null
    private fun JsonObject.obj(name: String): JsonObject? = get(name)?.asObject()
    private fun JsonObject.array(name: String) = get(name)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.bool(name: String): Boolean? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean

    private fun JsonElement.intOrNull(): Int? {
        if (!isJsonPrimitive || !asJsonPrimitive.isNumber) return null
        val value = asDouble
        return if (value == Math.floor(value) && value in -1e9..1e9) value.toInt() else null
    }

    private fun JsonObject.int(name: String, range: IntRange = 0..Int.MAX_VALUE): Int? =
        get(name)?.intOrNull()?.takeIf { it in range }

    private fun JsonObject.ms(name: String): Long? {
        val value = get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: return null
        if (value.isNaN() || value < 0 || value > MAX_SECONDS) return null
        return (value * 1000).roundToLong()
    }
}
