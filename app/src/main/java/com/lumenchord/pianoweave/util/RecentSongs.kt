package com.lumenchord.pianoweave.util

import android.content.SharedPreferences
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.midi.isSharedSourceKey

/**
 * When each song was last opened in the piano roll, for the Learn screen's "Recent" list: the songs most recently
 * added or used. Kept by the song's library key ([StoredMidi.videoUrl], the key Drive sync matches songs by, so
 * a song's levels are one entry and a re-download keeps its entry) in the progress file ([AppPrefs.RECENT_SONG_USES]),
 * and, with cloud sync on, merged with the account's copy ([AccountProgress.toJson]): per song the later time wins.
 *
 * Only songs in the library are kept, here and in the account's copy, so it stays as small as the library
 * (and never more than [MAX_ENTRIES]). Legacy shared keys ("file://<name>") name different songs on different
 * devices, so they stay on this device.
 */
object RecentSongs {
    internal const val MAX_ENTRIES = 300

    /** The song's key in the uses. */
    val StoredMidi.recentKey: String get() = videoUrl

    fun read(prefs: SharedPreferences): Map<String, Long> = parse(prefs.getString(AppPrefs.RECENT_SONG_USES, null))

    internal fun parse(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return emptyMap()
        return fromJson(obj)
    }

    /** Valid entries only: a key and a positive time. */
    internal fun fromJson(obj: JsonObject): Map<String, Long> = buildMap {
        for ((key, value) in obj.entrySet()) {
            val at = runCatching { value.asLong }.getOrNull() ?: continue
            if (key.isNotEmpty() && at > 0L) put(key, at)
        }
    }

    internal fun toJson(uses: Map<String, Long>, forAccount: Boolean = false): JsonObject = JsonObject().apply {
        for ((key, at) in uses) if (!forAccount || !key.isSharedSourceKey) addProperty(key, at)
    }

    /** Only songs in [libraryKeys], at most [MAX_ENTRIES] (the latest). */
    internal fun pruned(uses: Map<String, Long>, libraryKeys: Set<String>): Map<String, Long> {
        val kept = uses.filterKeys { it in libraryKeys }
        if (kept.size <= MAX_ENTRIES) return kept
        return kept.entries.sortedByDescending { it.value }.take(MAX_ENTRIES).associate { it.key to it.value }
    }

    /** Per song the later time; songs not in [libraryKeys] dropped (deleted here, or there). */
    internal fun merged(local: Map<String, Long>, remote: Map<String, Long>, libraryKeys: Set<String>): Map<String, Long> {
        val all = local.toMutableMap()
        for ((key, at) in remote) {
            if (key.isSharedSourceKey) continue
            if (at > (all[key] ?: 0L)) all[key] = at
        }
        return pruned(all, libraryKeys)
    }

    private fun write(prefs: SharedPreferences, uses: Map<String, Long>) {
        // apply(): read back at once from memory, on disk soon after (opening a song is on the main thread)
        prefs.edit().putString(AppPrefs.RECENT_SONG_USES, toJson(uses).toString()).apply()
    }

    /** [song] was opened at [now]; returns the uses as stored. */
    @Synchronized // Opening a song (main thread) and a merge (sync) both rewrite the uses
    fun recordUse(prefs: SharedPreferences, song: StoredMidi, library: List<StoredMidi>, now: Long): Map<String, Long> {
        val keys = library.mapTo(HashSet()) { it.recentKey } + song.recentKey
        val uses = pruned(read(prefs) + (song.recentKey to now), keys)
        write(prefs, uses)
        return uses
    }

    /** Drops the songs no longer in [library]; writes only when something went. Returns the uses as stored. */
    @Synchronized
    fun prune(prefs: SharedPreferences, library: List<StoredMidi>): Map<String, Long> {
        val uses = read(prefs)
        val kept = pruned(uses, library.mapTo(HashSet()) { it.recentKey })
        if (kept.size != uses.size) write(prefs, kept)
        return kept
    }

    /** Merges the account's copy ([remote], null if it has none); returns whether this device's uses changed. */
    @Synchronized
    internal fun merge(prefs: SharedPreferences, remote: JsonObject?, libraryKeys: Set<String>): Boolean {
        val local = read(prefs)
        val merged = merged(local, remote?.let(::fromJson).orEmpty(), libraryKeys)
        if (merged == local) return false
        write(prefs, merged)
        return true
    }

    /**
     * The "Recent" list: [library] (deleted songs already left out) newest first, each song at the later of when it
     * was added and when it was last opened, without [exclude], at most [limit]. Ties as the library orders them.
     */
    fun ordered(library: List<StoredMidi>, uses: Map<String, Long>, exclude: StoredMidi?, limit: Int): List<StoredMidi> =
        library.asSequence()
            .filter { !it.isDeleted && it.file != exclude?.file }
            .sortedWith(
                compareByDescending<StoredMidi> { maxOf(it.addedAt, uses[it.recentKey] ?: 0L) }.thenBy { it.videoUrl }
            )
            .take(limit)
            .toList()
}
