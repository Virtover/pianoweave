package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest
import kotlin.math.roundToLong

/** A line of a song's lyrics: its words, sung from [startMs] into the song (the MIDI's time), to [endMs] when known. */
data class LyricLine(val startMs: Long, val text: String, val endMs: Long? = null)

private fun digest(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    .take(8).joinToString("") { "%02x".format(it) }

private fun linesJson(lines: List<LyricLine>) = JsonArray().apply {
    for (l in lines) add(JsonObject().apply {
        addProperty("start_ms", l.startMs)
        l.endMs?.let { addProperty("end_ms", it) }
        addProperty("text", l.text)
    })
}

/** Lines as kept: in order of time, each start its own (a later one moved on by a millisecond), bounded, never blank. */
private fun clean(lines: List<LyricLine>): List<LyricLine> {
    val out = ArrayList<LyricLine>()
    for (l in lines.sortedBy { it.startMs }.take(Lyrics.MAX_LINES)) {
        val text = Lyrics.cleanText(l.text)
        if (text.isEmpty() || l.startMs < 0) continue
        val start = out.lastOrNull()?.let { maxOf(l.startMs, it.startMs + 1) } ?: l.startMs
        out += LyricLine(start, text, l.endMs?.takeIf { it > start })
    }
    return out
}

private fun readLines(array: JsonArray): List<LyricLine> = array.map { element ->
    val e = element.asJsonObject
    LyricLine(e.get("start_ms").asLong, e.get("text").asString, e.get("end_ms")?.asLong)
}

/**
 * A song's lyrics as the server found them in its video's captions ([source] `captions`; [automatic] for a site's
 * automatic captions, less exact; [language] the track's code), in the song's own time. Made once per job and kept per
 * song (by its MIDI's hash, as the user's edits are) and synced as a song sidecar of its own kind, `song-lyrics`.
 */
class SongLyrics(val source: String, val automatic: Boolean, val language: String?, lines: List<LyricLine>) {
    val lines: List<LyricLine> = clean(lines)

    fun toJson(): String = JsonObject().apply {
        addProperty("version", Lyrics.FORMAT)
        addProperty("source", source)
        addProperty("automatic", automatic)
        language?.let { addProperty("language", it) }
        add("lines", linesJson(lines))
    }.toString()

    /** The same lyrics on every device: they have no time of their own, so two devices that fetched them agree. */
    val version: String get() = digest(toJson())

    override fun equals(other: Any?) = other is SongLyrics && other.toJson() == toJson()
    override fun hashCode() = toJson().hashCode()

    companion object {
        /** The server's answer (`GET /api/transcriptions/{id}/lyrics`), its times in seconds; null if it isn't one. */
        fun fromServer(json: String): SongLyrics? = try {
            val root = JsonParser.parseString(json).asJsonObject
            val lines = root.getAsJsonArray("lines").mapNotNull { element ->
                val e = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val start = e.get("start")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: return@mapNotNull null
                val end = e.get("end")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble
                val text = e.get("text")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
                if (start.isNaN() || start < 0 || start > 1e7) null
                else LyricLine((start * 1000).roundToLong(), text, end?.takeIf { !it.isNaN() && it in start..1e7 }?.let { (it * 1000).roundToLong() })
            }
            SongLyrics(
                root.get("source")?.takeIf { it.isJsonPrimitive }?.asString?.take(20) ?: "captions",
                root.get("automatic")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean ?: false,
                root.get("language")?.takeIf { it.isJsonPrimitive }?.asString?.take(20),
                lines
            )
        } catch (e: RuntimeException) {
            null
        } catch (e: StackOverflowError) {
            null
        }

        /** As kept ([toJson]); null for anything else, or a newer format ([Lyrics.isNewer]). */
        fun parse(json: String): SongLyrics? = try {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.get("version").asInt != Lyrics.FORMAT) null
            else SongLyrics(root.get("source").asString, root.get("automatic").asBoolean, root.get("language")?.asString,
                readLines(root.getAsJsonArray("lines")))
        } catch (e: RuntimeException) {
            null
        } catch (e: StackOverflowError) {
            null
        }
    }
}

/**
 * The user's own lyrics of a song: once they change anything, the whole list of lines as they made it, shown instead
 * of the captions and never replaced by captions fetched again. Made at [at]; of two devices' lyrics the later stands
 * whole (lines are too free to merge one by one). [isReset]: given back to the captions at [at], kept (and synced) so
 * no device's older lyrics come back.
 */
class LyricEdits(val at: Long, lines: List<LyricLine>, val isReset: Boolean = false) {
    val lines: List<LyricLine> = if (isReset) emptyList() else clean(lines)

    fun merge(other: LyricEdits): LyricEdits = maxOf(this, other, compareBy({ it.at }, { it.toJson() }))

    fun toJson(): String = JsonObject().apply {
        addProperty("version", Lyrics.FORMAT)
        addProperty("at", at)
        if (isReset) addProperty("reset", true)
        add("lines", linesJson(lines))
    }.toString()

    val version: String get() = digest(toJson())

    override fun equals(other: Any?) = other is LyricEdits && other.toJson() == toJson()
    override fun hashCode() = toJson().hashCode()

    companion object {
        fun parse(json: String): LyricEdits? = try {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.get("version").asInt != Lyrics.FORMAT) null
            else LyricEdits(root.get("at").asLong, readLines(root.getAsJsonArray("lines")), root.get("reset")?.asBoolean ?: false)
        } catch (e: RuntimeException) {
            null
        } catch (e: StackOverflowError) {
            null
        }
    }
}

/** Lyrics as shown, and what the editor does to them: every change gives a new list of lines (kept as [LyricEdits]). */
object Lyrics {
    const val FORMAT = 1
    const val MAX_LINES = 3_000
    const val MAX_TEXT = 200
    /** Pasted words with no time to go by: each line this long after the one before, and all of them within this after a single one. */
    private const val PASTED_LINE_MS = 4_000L
    private const val ALONE_MS = 8_000L

    /** One line of words: no control characters or line breaks, spaces collapsed, at most [MAX_TEXT] characters. */
    fun cleanText(text: String): String =
        text.map { if (it.isISOControl() || it == '\n') ' ' else it }.joinToString("").replace(Regex("\\s+"), " ").trim().take(MAX_TEXT).dropLastWhile { it.isHighSurrogate() }.trim()

    fun isNewer(json: String): Boolean =
        runCatching { JsonParser.parseString(json).asJsonObject.get("version").asInt > FORMAT }.getOrDefault(false)

    /** The lines shown: the user's, where they made their own, else the captions'. */
    fun shown(captions: SongLyrics?, edits: LyricEdits?): List<LyricLine> =
        edits?.takeIf { !it.isReset }?.lines ?: captions?.lines.orEmpty()

    /** Whether what is shown is the captions' own: and automatic captions say so. */
    fun isCaptions(edits: LyricEdits?) = edits == null || edits.isReset

    /** The line starting at [startMs], or -1. */
    fun indexAt(lines: List<LyricLine>, startMs: Long) = lines.indexOfFirst { it.startMs == startMs }

    /** Line [index]'s words now [text] (blank: the line removed). */
    fun withText(lines: List<LyricLine>, index: Int, text: String): List<LyricLine> {
        val clean = cleanText(text)
        if (index !in lines.indices) return lines
        if (clean.isEmpty()) return remove(lines, index)
        return lines.toMutableList().apply { this[index] = this[index].copy(text = clean) }
    }

    /** A new line of [text] from [startMs] (where none starts). */
    fun add(lines: List<LyricLine>, startMs: Long, text: String): List<LyricLine> {
        val clean = cleanText(text)
        if (clean.isEmpty() || lines.any { it.startMs == startMs }) return lines
        return (lines + LyricLine(startMs, clean)).sortedBy { it.startMs }
    }

    fun remove(lines: List<LyricLine>, index: Int): List<LyricLine> =
        if (index in lines.indices) lines.toMutableList().apply { removeAt(index) } else lines

    /**
     * Line [index] split before character [at] of its words: the rest a line of its own from [startMs] (a time
     * between this line's start and the next's; the caller finds one on the beat grid).
     */
    fun split(lines: List<LyricLine>, index: Int, at: Int, startMs: Long): List<LyricLine> {
        val line = lines.getOrNull(index) ?: return lines
        val head = cleanText(line.text.take(at))
        val tail = cleanText(line.text.drop(at))
        val next = lines.getOrNull(index + 1)?.startMs ?: Long.MAX_VALUE
        if (head.isEmpty() || tail.isEmpty() || startMs <= line.startMs || startMs >= next) return lines
        return lines.toMutableList().apply {
            this[index] = line.copy(text = head, endMs = null)
            add(index + 1, LyricLine(startMs, tail, line.endMs))
        }
    }

    /** Line [index] and the next as one line, from the first's start. */
    fun joinNext(lines: List<LyricLine>, index: Int): List<LyricLine> {
        val line = lines.getOrNull(index) ?: return lines
        val next = lines.getOrNull(index + 1) ?: return lines
        return lines.toMutableList().apply {
            this[index] = LyricLine(line.startMs, cleanText(line.text + " " + next.text), next.endMs)
            removeAt(index + 1)
        }
    }

    /** Line [index] starting at [startMs] instead, which must stay after the line before it and before the next. */
    fun moveStart(lines: List<LyricLine>, index: Int, startMs: Long): List<LyricLine> {
        val line = lines.getOrNull(index) ?: return lines
        val before = lines.getOrNull(index - 1)?.startMs ?: -1
        val after = lines.getOrNull(index + 1)?.startMs ?: Long.MAX_VALUE
        if (startMs <= before || startMs >= after || startMs < 0) return lines
        return lines.toMutableList().apply { this[index] = line.copy(startMs = startMs, endMs = line.endMs?.takeIf { it > startMs }) }
    }

    /**
     * A whole text pasted as the lyrics: its lines (blank ones dropped) one to each of [timings] in order (the
     * existing lines' starts, or, for a song without lines, where the chart's lines start); lines past the last timing
     * go on after it at [extraStarts] (where further chart lines start); where they are still more, they are spread evenly
     * over those times, so none is lost or piled up at the end.
     */
    fun paste(text: String, timings: List<Long>, extraStarts: List<Long>): List<LyricLine> {
        val words = text.lines().map { cleanText(it) }.filter { it.isNotEmpty() }.take(MAX_LINES)
        if (words.isEmpty()) return emptyList()
        val starts = (timings.sorted() + extraStarts.filter { e -> timings.none { it >= e } }.sorted()).distinct()
        if (starts.isEmpty()) return words.mapIndexed { i, w -> LyricLine(i * PASTED_LINE_MS, w) }
        if (words.size <= starts.size) return words.mapIndexed { i, w -> LyricLine(starts[i], w) }
        // The last time holds as long as the one before it did
        val ends = starts + (starts.last() + (starts.last() - (starts.getOrNull(starts.size - 2) ?: (starts.last() - ALONE_MS))).coerceAtLeast(words.size.toLong()))
        var last = -1L
        return words.mapIndexed { i, w ->
            val at = i.toLong() * starts.size
            val slot = (at / words.size).toInt()
            last = maxOf(last + 1, ends[slot] + (ends[slot + 1] - ends[slot]) * (at % words.size) / words.size)
            LyricLine(last, w)
        }
    }
}

/** The captions of a song as a song sidecar of their own kind, `song-lyrics`: the same on every device. */
fun songLyricsSidecars(store: SongFileStore) = UserSidecars(
    store = store,
    kind = "song-lyrics",
    parse = SongLyrics::parse,
    isNewer = Lyrics::isNewer,
    // Both from the same job's captions; of two that differ (a job made again), one chosen the same way everywhere
    merge = { ours, theirs -> minOf(ours, theirs, compareBy { it.toJson() }) },
    json = { it.toJson() },
    version = { it.version },
    updatedAt = { 0L }
)

/** The user's own lyrics as a song sidecar of their own kind, `lyric-edits`: the later device's stand. */
fun lyricEditSidecars(store: SongFileStore) = UserSidecars(
    store = store,
    kind = "lyric-edits",
    parse = LyricEdits::parse,
    isNewer = Lyrics::isNewer,
    merge = { ours, theirs -> ours.merge(theirs) },
    json = { it.toJson() },
    version = { it.version },
    updatedAt = { it.at }
)
