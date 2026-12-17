package com.lumenchord.pianoweave.sheet

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.floor
import kotlin.math.roundToLong

/** Note values as the server names them (`type`), longest first. */
enum class NoteValue(val apiName: String) {
    WHOLE("whole"), HALF("half"), QUARTER("quarter"), EIGHTH("eighth"), SIXTEENTH("16th");

    /** Drawn with an open notehead. */
    val isOpen: Boolean get() = this == WHOLE || this == HALF
    val hasStem: Boolean get() = this != WHOLE
    val flags: Int get() = when (this) { EIGHTH -> 1; SIXTEENTH -> 2; else -> 0 }

    companion object {
        fun of(name: String): NoteValue? = entries.firstOrNull { it.apiName == name }
    }
}

/**
 * One note of a chord. [step] is its letter (C..B), [alter] -1 flat / 0 / 1 sharp, [accidental] the sign written
 * before it (same scale, null for none), [onsetMs] when it was played in the song, as the falling notes have it.
 */
data class SheetNote(
    val pitch: Int,
    val step: Char,
    val alter: Int,
    val octave: Int,
    val accidental: Int?,
    val onsetMs: Long
) {
    /** Diatonic position counted in steps from C-1, so a staff line or space is one step apart. */
    val diatonic: Int get() = (octave + 1) * 7 + "CDEFGAB".indexOf(step)
}

/** A chord or, with no [notes], a rest, on [staff] 1 (treble) or 2 (bass). Positions are in grid steps. */
data class SheetEvent(
    val staff: Int,
    val measure: Int,
    val start: Int,
    val duration: Int,
    val value: NoteValue,
    val dots: Int,
    val timeMs: Long,
    val notes: List<SheetNote>,
    val tieStart: Boolean,
    val tieStop: Boolean,
    val wholeMeasure: Boolean
) {
    val isRest: Boolean get() = notes.isEmpty()
}

/** A bar: [start] and [length] in grid steps, [time] the meter written at it (null where it doesn't change). */
data class SheetMeasure(
    val number: Int,
    val start: Int,
    val length: Int,
    val timeMs: Long,
    val time: Pair<Int, Int>?
)

/** The sheet music of a song, as the server made it (`POST /api/sheet-music`, version 1). */
class SheetScore(
    val title: String,
    /** Sharps (positive) or flats (negative) in the key signature. */
    val fifths: Int,
    val isMinor: Boolean,
    /** Grid steps per quarter note. */
    val divisions: Int,
    val measures: List<SheetMeasure>,
    /** Sorted by measure, then staff, then start. */
    val events: List<SheetEvent>,
    val endMs: Long
) {
    val totalSteps: Int = measures.last().let { it.start + it.length }

    // (song ms, grid position) at every bar and event start, both rising: where the cursor is at a time
    private val anchorMs: LongArray
    private val anchorPos: IntArray

    init {
        val anchors = (measures.map { it.timeMs to it.start } + events.map { it.timeMs to it.start } +
                listOf(endMs to totalSteps))
            .distinct()
            .sortedWith(compareBy({ it.second }, { it.first }))
        val ms = ArrayList<Long>()
        val pos = ArrayList<Int>()
        for ((t, p) in anchors) {
            // Rounding can make a later position a millisecond earlier: keep both rising
            if (pos.isNotEmpty() && (p <= pos.last() || t <= ms.last())) continue
            ms += t
            pos += p
        }
        anchorMs = ms.toLongArray()
        anchorPos = pos.toIntArray()
    }

    /** The grid position (fractional) played at [ms] of the song, for the cursor; 0 before, [totalSteps] after. */
    fun positionAt(ms: Long): Float {
        if (anchorMs.isEmpty() || ms <= anchorMs[0]) return anchorPos.firstOrNull()?.toFloat() ?: 0f
        if (ms >= anchorMs.last()) return anchorPos.last().toFloat()
        var low = 0
        var high = anchorMs.size - 1
        while (high - low > 1) {
            val mid = (low + high) ushr 1
            if (anchorMs[mid] <= ms) low = mid else high = mid
        }
        val span = (anchorMs[high] - anchorMs[low]).toFloat()
        val fraction = if (span <= 0f) 0f else (ms - anchorMs[low]) / span
        return anchorPos[low] + fraction * (anchorPos[high] - anchorPos[low])
    }

    /** Index of the bar holding grid position [position]. */
    fun measureAt(position: Float): Int {
        var low = 0
        var high = measures.size - 1
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (measures[mid].start <= position) low = mid else high = mid - 1
        }
        return low
    }
}

/** What [SheetScoreParser.parse] made of the server's answer. */
sealed interface SheetParse {
    data class Ok(val score: SheetScore) : SheetParse
    /** A newer format than this app knows: the app needs an update. */
    data object NewerVersion : SheetParse
    /** Not sheet music this app can draw: damaged, cut off, or out of bounds. Never drawn. */
    data class Invalid(val reason: String) : SheetParse
}

/**
 * Reads the server's sheet music JSON. Everything is checked before anything is drawn: the answer may be cut off
 * by a lost connection or a full disk, or damaged in the cache, and a bad index must never crash the drawing.
 * Never throws.
 */
object SheetScoreParser {
    const val VERSION = 1
    const val MAX_MEASURES = 5_000
    const val MAX_EVENTS = 200_000
    const val MAX_CHORD = 32
    private const val MAX_SECONDS = 10_000_000.0
    private const val MAX_STEPS_PER_MEASURE = 256

    private class Bad(reason: String) : Exception(reason)

    fun parse(json: String): SheetParse = try {
        // kotlinx.serialization reads deep nesting (a hostile server's) without running out of stack
        val root = Json.parseToJsonElement(json)
        if (root !is JsonObject) throw Bad("not an object")
        read(root)
    } catch (e: Bad) {
        SheetParse.Invalid(e.message ?: "invalid")
    } catch (e: Exception) {
        // The JSON reader's own errors (malformed or cut-off JSON), and anything else: a bad answer is never a crash
        SheetParse.Invalid(e::class.simpleName ?: "invalid")
    }

    private fun read(root: JsonObject): SheetParse {
        val version = root.int("version", 1, Int.MAX_VALUE)
        if (version > VERSION) return SheetParse.NewerVersion
        val divisions = root.int("divisions", 1, 16)
        val key = root.obj("key")
        val fifths = key.int("fifths", -7, 7)
        val minor = key.string("mode") == "minor"

        val measureArray = root.array("measures")
        if (measureArray.size == 0 || measureArray.size > MAX_MEASURES) throw Bad("measures")
        val measures = ArrayList<SheetMeasure>(measureArray.size)
        var expectedStart = 0
        for (element in measureArray) {
            val m = element.obj()
            val start = m.int("start", 0, Int.MAX_VALUE)
            val length = m.int("length", 1, MAX_STEPS_PER_MEASURE)
            // Bars follow one another with no gap or overlap: positions map to exactly one bar
            if (start != expectedStart) throw Bad("measure start")
            expectedStart = start + length
            val time = m["time"]?.takeIf { it !is JsonNull }?.let {
                val pair = it.jsonArray
                if (pair.size != 2) throw Bad("time")
                val beats = pair[0].lenientInt()
                val beatType = pair[1].lenientInt()
                if (beats !in 1..64 || beatType !in listOf(1, 2, 4, 8, 16)) throw Bad("time")
                beats to beatType
            }
            measures += SheetMeasure(m.int("number", 0, Int.MAX_VALUE), start, length, m.ms("seconds"), time)
        }

        val eventArray = root.array("events")
        if (eventArray.size > MAX_EVENTS) throw Bad("events")
        val events = ArrayList<SheetEvent>(eventArray.size)
        for (element in eventArray) {
            val e = element.obj()
            val measureIndex = e.int("measure", 0, measures.size - 1)
            val measure = measures[measureIndex]
            val start = e.int("start", measure.start, measure.start + measure.length - 1)
            val duration = e.int("duration", 1, measure.start + measure.length - start)
            val value = NoteValue.of(e.string("type") ?: throw Bad("type")) ?: throw Bad("type")
            val noteArray = e["notes"]?.takeIf { it !is JsonNull }?.jsonArray
            if (noteArray != null && noteArray.size > MAX_CHORD) throw Bad("chord")
            val notes = noteArray?.map { readNote(it.obj()) }.orEmpty()
            events += SheetEvent(
                staff = e.int("staff", 1, 2),
                measure = measureIndex,
                start = start,
                duration = duration,
                value = value,
                dots = e.int("dots", 0, 1),
                timeMs = e.ms("seconds"),
                notes = notes,
                tieStart = notes.isNotEmpty() && e.bool("tie_start"),
                tieStop = notes.isNotEmpty() && e.bool("tie_stop"),
                wholeMeasure = e.bool("whole_measure")
            )
        }
        events.sortWith(compareBy({ it.measure }, { it.staff }, { it.start }))
        val title = (root.string("title") ?: "").filter { !it.isISOControl() }.take(200)
        return SheetParse.Ok(SheetScore(title, fifths, minor, divisions, measures, events, root.ms("seconds")))
    }

    private fun readNote(n: JsonObject): SheetNote {
        val step = n.string("step")?.singleOrNull()?.takeIf { it in "CDEFGAB" } ?: throw Bad("step")
        val accidental = when (n.string("accidental")) {
            null -> null
            "sharp" -> 1
            "flat" -> -1
            "natural" -> 0
            else -> throw Bad("accidental")
        }
        return SheetNote(
            pitch = n.int("pitch", 0, 127),
            step = step,
            alter = n.int("alter", -1, 1),
            octave = n.int("octave", -1, 9),
            accidental = accidental,
            onsetMs = n.ms("onset")
        )
    }

    private fun JsonElement.obj(): JsonObject = this as? JsonObject ?: throw Bad("object")
    private fun JsonObject.obj(name: String): JsonObject = get(name)?.obj() ?: throw Bad(name)
    private fun JsonObject.array(name: String): JsonArray = get(name) as? JsonArray ?: throw Bad(name)

    private fun JsonObject.string(name: String): String? =
        (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(name: String): Boolean =
        (get(name) as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull() ?: false

    /** A JSON number's value; null for anything else (a string, a boolean, null, an object or an array). */
    private fun JsonObject.number(name: String): Double? =
        (get(name) as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull }?.content?.toDoubleOrNull()

    /** An int as Gson read it: a number cut to an int, or a string of digits. */
    private fun JsonElement.lenientInt(): Int {
        val primitive = jsonPrimitive
        if (primitive is JsonNull) throw Bad("null")
        val text = primitive.content
        return if (primitive.isString) text.toInt()
            else text.toIntOrNull() ?: text.toLongOrNull()?.toInt() ?: text.toDouble().toInt()
    }

    private fun JsonObject.int(name: String, min: Int, max: Int): Int {
        val value = number(name) ?: throw Bad(name)
        if (value != floor(value) || value < min || value > max) throw Bad(name)
        return value.toInt()
    }

    private fun JsonObject.ms(name: String): Long {
        val value = number(name) ?: throw Bad(name)
        if (value.isNaN() || value < 0 || value > MAX_SECONDS) throw Bad(name)
        return (value * 1000).roundToLong()
    }
}
