package com.lumenchord.pianoweave.sheet

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lumenchord.pianoweave.cloud.SidecarSource
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * A name the user gave a section of a song's chord chart: the section starting at bar [start] in [group], or, with
 * [wholeGroup], every section of that group (then [start] is the group's first). A blank [name] gives the guessed
 * name back, and still counts as an edit, made at [at], so it wins over an older name from another device.
 */
data class SectionRename(val start: Int, val group: Int, val wholeGroup: Boolean, val name: String, val at: Long) {
    internal val slot get() = Triple(start, group, wholeGroup)
}

/**
 * The section names the user wrote for one song, apart from the chart the server made: a chart made again (another
 * server, a newer engraving) never loses them, as they are matched by a section's first bar and group, not stored in
 * it. Two devices' edits merge entry by entry, the later of two edits of one section winning ([merge]).
 */
class SectionNames(entries: Collection<SectionRename>) {
    val entries: List<SectionRename> = entries.sortedWith(compareBy({ it.start }, { it.group }, { it.wholeGroup }))

    fun isEmpty() = entries.isEmpty()

    /**
     * What the user called section [index] of [chart], or null for the guessed name: its own name, else its group's
     * (with [ordinal], its place among the group's sections, when the group has more than one; 0 when it has one).
     */
    fun nameOf(chart: ChordChart, index: Int): UserName? {
        val section = chart.sections.getOrNull(index) ?: return null
        // A blank name of its own is one given back: the group's, if any, shows
        entries.firstOrNull { !it.wholeGroup && it.start == section.start && it.group == section.group && it.name.isNotBlank() }
            ?.let { return UserName(it.name, 0) }
        val members = chart.sections.withIndex().filter { it.value.group == section.group }
        val first = members.first().value
        val group = entries.firstOrNull { it.wholeGroup && it.start == first.start && it.group == section.group } ?: return null
        if (group.name.isBlank()) return null
        return UserName(group.name, if (members.size > 1) members.indexOfFirst { it.index == index } + 1 else 0)
    }

    /** A name the user gave, and its number among its group's sections (0: written alone). */
    data class UserName(val name: String, val ordinal: Int)

    /**
     * These names with [name] given to section [index] of [chart] at [at] (blank: back to the guess); with
     * [wholeGroup], to every section of its group, and the group's sections lose names of their own.
     */
    fun renamed(chart: ChordChart, index: Int, name: String, wholeGroup: Boolean, at: Long): SectionNames {
        val section = chart.sections.getOrNull(index) ?: return this
        val clean = clean(name)
        if (!wholeGroup) return with(SectionRename(section.start, section.group, false, clean, at))
        val first = chart.sections.first { it.group == section.group }
        var names = with(SectionRename(first.start, section.group, true, clean, at))
        for (member in chart.sections.filter { it.group == section.group }) {
            val own = names.entries.firstOrNull { !it.wholeGroup && it.start == member.start && it.group == member.group }
            if (own != null && own.name.isNotBlank()) names = names.with(SectionRename(member.start, member.group, false, "", at))
        }
        return names
    }

    private fun with(rename: SectionRename): SectionNames = SectionNames(entries.filter { it.slot != rename.slot } + rename)

    /** Both sets of edits: for each section, the later; of two at the same moment, the same one on every device. */
    fun merge(other: SectionNames): SectionNames =
        SectionNames((entries + other.entries).groupBy { it.slot }.values.map { edits ->
            edits.maxWith(compareBy({ it.at }, { it.name }))
        }.take(MAX_ENTRIES))

    fun toJson(): String {
        val array = JsonArray()
        for (e in entries) array.add(JsonObject().apply {
            addProperty("start", e.start)
            addProperty("group", e.group)
            if (e.wholeGroup) addProperty("whole_group", true)
            addProperty("name", e.name)
            addProperty("at", e.at)
        })
        return JsonObject().apply {
            addProperty("version", FORMAT)
            add("names", array)
        }.toString()
    }

    /** Names the same edits on every device: changes with any of them, so a sync sees an edit from the listing. */
    val version: String
        get() = MessageDigest.getInstance("SHA-256").digest(toJson().toByteArray(Charsets.UTF_8))
            .take(8).joinToString("") { "%02x".format(it) }

    override fun equals(other: Any?) = other is SectionNames && other.entries == entries
    override fun hashCode() = entries.hashCode()

    companion object {
        const val FORMAT = 1
        const val MAX_ENTRIES = 1_000
        const val MAX_NAME = 60
        val EMPTY = SectionNames(emptyList())

        /** A name as kept: one line, no control characters, at most [MAX_NAME] characters. */
        fun clean(name: String): String = name.filter { !it.isISOControl() }.trim().take(MAX_NAME).trim()

        /** Never throws; entries that are damaged are left out. */
        fun parse(json: String): SectionNamesParse = try {
            val root = JsonParser.parseString(json).asJsonObject
            val format = root.get("version").asInt
            when {
                format > FORMAT -> SectionNamesParse.Newer
                format < 1 -> SectionNamesParse.Invalid
                else -> SectionNamesParse.Ok(SectionNames(root.getAsJsonArray("names").mapNotNull { element ->
                    try {
                        val e = element.asJsonObject
                        val start = e.get("start").asInt
                        val group = e.get("group").asInt
                        val at = e.get("at").asLong
                        if (start < 0 || group < 0 || at < 0) null
                        else SectionRename(start, group, e.get("whole_group")?.asBoolean ?: false, clean(e.get("name").asString), at)
                    } catch (e: RuntimeException) {
                        null
                    }
                }.distinctBy { it.slot }.take(MAX_ENTRIES)))
            }
        } catch (e: RuntimeException) {
            SectionNamesParse.Invalid
        } catch (e: StackOverflowError) {
            SectionNamesParse.Invalid
        }
    }
}

/** What [SectionNames.parse] made of stored or synced names. */
sealed interface SectionNamesParse {
    data class Ok(val names: SectionNames) : SectionNamesParse
    /** Written by a newer version: left as it is. */
    data object Newer : SectionNamesParse
    data object Invalid : SectionNamesParse
}

/**
 * The section names of every song on this device, one small file each, named by the song's [songKey]: the SHA-256
 * of its MIDI file (all its levels, no sidecars), the same on every device. Written to a temporary file and renamed,
 * so a crash leaves the old names or the new ones.
 */
class SectionNameStore(private val dir: File) {

    fun read(songKey: String): SectionNames? {
        val file = fileFor(songKey) ?: return null
        if (!file.isFile || file.length() > MAX_FILE_BYTES) return null
        return (SectionNames.parse(runCatching { file.readText() }.getOrNull() ?: return null) as? SectionNamesParse.Ok)?.names
    }

    /** Whether names are kept for [songKey], and their version (without parsing more than needed). */
    fun version(songKey: String): String? = read(songKey)?.takeIf { !it.isEmpty() }?.version

    /** Keeps [names] for [songKey]; none at all removes the file. Throws on I/O failure (the old file stays). */
    fun write(songKey: String, names: SectionNames) {
        val file = fileFor(songKey) ?: return
        if (names.isEmpty()) {
            file.delete()
            return
        }
        dir.mkdirs()
        val temp = File(dir, file.name + ".tmp-" + System.nanoTime())
        try {
            FileOutputStream(temp).use { out ->
                out.write(names.toJson().toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun delete(songKey: String) {
        fileFor(songKey)?.delete()
    }

    private fun fileFor(songKey: String) =
        if (songKey.length == 64 && songKey.all { it in '0'..'9' || it in 'a'..'f' }) File(dir, "$songKey.json") else null

    companion object {
        private const val MAX_FILE_BYTES = 256 * 1024

        /** The key of a song's MIDI file as stored on the device (no sidecars: [SongSidecars.strip]). */
        fun songKey(midi: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(midi).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Section names as a song sidecar ([SongSidecars]): a kind the user writes, of its own (`section-names`, one per song,
 * versioned by its contents), so nothing the server makes replaces it. Taking Drive's merges it into this device's,
 * entry by entry ([SectionNames.merge]), and what is uploaded next is that merge, so edits of different sections on
 * two devices both stay, and of one section the later.
 */
class SectionNameSidecars(private val store: SectionNameStore) : SidecarSource {

    override fun owns(kind: String) = kind == KIND

    override fun ids(song: SongContent): List<String> =
        listOfNotNull(store.version(keyOf(song))?.let { "$KIND/$NAME/$it" })

    override fun read(song: SongContent): List<SongSidecar> {
        val names = store.read(keyOf(song))?.takeIf { !it.isEmpty() } ?: return emptyList()
        return listOf(SongSidecar.of(KIND, NAME, names.version, names.entries.maxOf { it.at }, names.toJson().toByteArray(Charsets.UTF_8)))
    }

    override fun take(song: SongContent, sidecar: SongSidecar): SongSidecars.Taken {
        if (sidecar.kind != KIND || sidecar.name != NAME) return SongSidecars.Taken.FOREIGN
        val data = sidecar.unpack() ?: return SongSidecars.Taken.STALE
        val theirs = when (val parsed = SectionNames.parse(String(data, Charsets.UTF_8))) {
            is SectionNamesParse.Ok -> parsed.names
            SectionNamesParse.Newer -> return SongSidecars.Taken.FOREIGN
            SectionNamesParse.Invalid -> return SongSidecars.Taken.STALE
        }
        val key = keyOf(song)
        val ours = store.read(key) ?: SectionNames.EMPTY
        val merged = ours.merge(theirs)
        if (merged == ours) return SongSidecars.Taken.HELD
        return try {
            store.write(key, merged)
            SongSidecars.Taken.STORED
        } catch (e: Exception) {
            SongSidecars.Taken.FOREIGN
        }
    }

    private fun keyOf(song: SongContent): String {
        if (song.cacheKey.isNotEmpty()) synchronized(keyCache) { keyCache[song.cacheKey] }?.let { return it }
        val key = SectionNameStore.songKey(song.midi)
        if (song.cacheKey.isNotEmpty()) synchronized(keyCache) {
            if (keyCache.size > 4096) keyCache.clear()
            keyCache[song.cacheKey] = key
        }
        return key
    }

    companion object {
        const val KIND = "section-names"
        /** One set per song: the song's file is what names it. */
        const val NAME = "song"

        /** Hashing every song is the slow part of a sync: kept per file for the app's run. */
        private val keyCache = HashMap<String, String>()
    }
}
