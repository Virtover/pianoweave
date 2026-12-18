package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest

/** How new the server's way of making each is (`revisions` in its answer, `sheet_music_revisions` in server-info). */
data class Revisions(val score: Int, val chart: Int) {
    val id: String get() = "$score.$chart"

    fun of(part: MusicPart) = if (part == MusicPart.SCORE) score else chart

    companion object {
        /** Sheet music from before the server told them. */
        val FIRST = Revisions(1, 1)
        private const val MAX = 1_000_000

        fun parse(id: String): Revisions? = id.split('.').takeIf { it.size == 2 }
            ?.let { (s, c) -> Revisions(s.toIntOrNull() ?: return null, c.toIntOrNull() ?: return null) }?.takeIf { it.score in 1..MAX && it.chart in 1..MAX }

        /** The object the server sends; null for anything else (an older server sends none). */
        fun read(json: com.google.gson.JsonElement?): Revisions? = runCatching {
            val o = json?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
            parse("${o.get("score").asInt}.${o.get("chart").asInt}")
        }.getOrNull()
    }
}

/** What the server makes of a song: the sheet music and the chord chart, each with revisions of its own. */
enum class MusicPart { SCORE, CHART }

/**
 * Which version of one [MusicPart] a song shows, as the user chose: [shown] names the server's answer it is taken from
 * ([Revisions]), null the first one this song had. [previous] is what was shown before the last update ([canUndo]: one
 * can go back to it); [declined] the newest revision answered with "keep", or gone back from: not offered again.
 */
data class PartChoice(val shown: Revisions?, val previous: Revisions?, val canUndo: Boolean, val declined: Int, val at: Long)

/**
 * The user's choice of versions of a song's sheet music and chords. Kept in one small file per song, so an update, a
 * "keep" or an undo is one atomic write, whatever it takes with it; synced as a sidecar of its own, the latest choice
 * of each part winning ([merge]). Older app versions leave it in Drive and go on showing the first version.
 */
class MusicChoice(val parts: Map<MusicPart, PartChoice>) {

    operator fun get(part: MusicPart): PartChoice? = parts[part]

    /** Every answer of the server this choice names: shown, or to go back to. */
    val versions: Set<Revisions> get() = parts.values.flatMap { listOfNotNull(it.shown, it.previous) }.toSet()

    private fun with(of: Set<MusicPart>, now: Long, change: (MusicPart, PartChoice) -> PartChoice) = MusicChoice(parts + of.associateWith { part ->
        val old = parts[part] ?: PartChoice(null, null, false, 0, 0)
        // After what it follows, also where a clock was set back
        change(part, old).copy(at = maxOf(now, old.at + 1))
    })

    /** [of] shown from the answer [to] from now on. */
    fun updated(of: Set<MusicPart>, to: Revisions, now: Long) = with(of, now) { _, old ->
        if (old.shown == to) old else PartChoice(to, old.shown, true, old.declined, now)
    }

    /** The versions shown stay, and [to] isn't offered again. */
    fun kept(of: Set<MusicPart>, to: Revisions, now: Long) = with(of, now) { part, old -> old.copy(declined = maxOf(old.declined, to.of(part))) }

    /** What was shown before the last update again; that one isn't offered, but stays there to be chosen. */
    fun undone(of: Set<MusicPart>, now: Long) = with(of.filter { parts[it]?.canUndo == true }.toSet(), now) { part, old ->
        PartChoice(old.previous, null, false, maxOf(old.declined, old.shown?.of(part) ?: 0), now)
    }

    fun merge(other: MusicChoice) = MusicChoice(MusicPart.entries.mapNotNull { part ->
        // The later choice; the same moment on two devices: the same one on both
        listOfNotNull(parts[part], other.parts[part]).maxWithOrNull(compareBy({ it.at }, { it.toString() }))?.let { part to it }
    }.toMap())

    val updatedAt: Long get() = parts.values.maxOfOrNull { it.at } ?: 0

    fun toJson(): String = JsonObject().apply {
        addProperty("version", FORMAT)
        for (part in MusicPart.entries) parts[part]?.let { c ->
            add(part.name.lowercase(), JsonObject().apply {
                addProperty("shown", c.shown?.id ?: FIRST)
                if (c.canUndo) addProperty("previous", c.previous?.id ?: FIRST)
                if (c.declined > 0) addProperty("declined", c.declined)
                addProperty("at", c.at)
            })
        }
    }.toString()

    val version: String
        get() = MessageDigest.getInstance("SHA-256").digest(toJson().toByteArray(Charsets.UTF_8)).take(8).joinToString("") { "%02x".format(it) }

    override fun equals(other: Any?) = other is MusicChoice && other.parts == parts
    override fun hashCode() = parts.hashCode()

    companion object {
        const val FORMAT = 1
        /** A choice timed further ahead than this (a clock set wrong, a damaged file) counts as made now: it can't win every later sync. */
        const val MAX_AHEAD_MS = 24L * 60 * 60 * 1000
        private const val FIRST = "first"
        val NONE = MusicChoice(emptyMap())

        /** As kept ([toJson]); null for anything else, a damaged file or a newer format ([isNewer]). */
        fun parse(json: String): MusicChoice? = try {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.get("version").asInt != FORMAT) null
            else MusicChoice(MusicPart.entries.mapNotNull { part ->
                val o = root.get(part.name.lowercase())?.asJsonObject ?: return@mapNotNull null
                fun version(name: String) = o.get(name).asString.let { if (it == FIRST) null else Revisions.parse(it) ?: throw IllegalStateException(name) }
                val canUndo = o.has("previous")
                part to PartChoice(version("shown"), if (canUndo) version("previous") else null, canUndo,
                    (o.get("declined")?.asInt ?: 0).coerceAtLeast(0), o.get("at").asLong.coerceIn(0, System.currentTimeMillis() + MAX_AHEAD_MS))
            }.toMap())
        } catch (e: RuntimeException) {
            null
        } catch (e: StackOverflowError) {
            null
        }

        fun isNewer(json: String): Boolean = runCatching { JsonParser.parseString(json).asJsonObject.get("version").asInt > FORMAT }.getOrDefault(false)
    }
}

fun musicChoiceSidecars(store: SongFileStore) = UserSidecars(
    store = store,
    kind = "sheet-choice",
    parse = MusicChoice::parse,
    isNewer = MusicChoice::isNewer,
    merge = { ours, theirs -> ours.merge(theirs) },
    json = { it.toJson() },
    version = { it.version },
    updatedAt = { it.updatedAt }
)
