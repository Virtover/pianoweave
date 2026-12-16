package com.lumenchord.pianoweave.sheet

import com.lumenchord.pianoweave.cloud.SidecarSource
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecar
import com.lumenchord.pianoweave.cloud.SongSidecars
import com.lumenchord.pianoweave.midi.MidiVariants

/**
 * A song's sheet music as song sidecars ([SongSidecars]), so another device gets it with the song from Drive instead
 * of asking the server: the score, the chord chart and the MusicXML of every level, each named by its [SheetMusicStore]
 * key (the level's hash) and versioned by [SheetMusicStore.ENGRAVING]. The chart is a kind of its own (`sheet-chart`),
 * though the score holds it too: a score kept before charts existed and asked again for its chart is the same score,
 * so the chart travels as what is new, and versions before it leave the kind they don't know in Drive. One from Drive is kept only for a level of this very song and
 * after the checks a server's answer gets (a score that parses, a whole MusicXML document); an older engraving is
 * dropped, a newer one left in Drive for the app that can read it. Transposed MusicXML exports stay on the device.
 */
class SheetSidecars(private val store: SheetMusicStore) : SidecarSource {

    override fun owns(kind: String) = kindOf(kind) != null

    override fun ids(song: SongContent): List<String> =
        levelKeys(song).flatMap { key ->
            SYNCED.filter { store.contains(key, it) }.map { "${kindName(it)}/$key/$VERSION" }
        }

    override fun read(song: SongContent): List<SongSidecar> =
        levelKeys(song).flatMap { key ->
            SYNCED.mapNotNull { kind ->
                store.read(key, kind)?.let { SongSidecar.of(kindName(kind), key, VERSION, System.currentTimeMillis(), it) }
            }
        }

    override fun take(song: SongContent, sidecar: SongSidecar): SongSidecars.Taken {
        val kind = kindOf(sidecar.kind) ?: return SongSidecars.Taken.FOREIGN
        val engraving = sidecar.version.toIntOrNull() ?: return SongSidecars.Taken.FOREIGN
        if (engraving > SheetMusicStore.ENGRAVING) return SongSidecars.Taken.FOREIGN
        if (engraving < SheetMusicStore.ENGRAVING || sidecar.name !in levelKeys(song)) return SongSidecars.Taken.STALE
        if (store.read(sidecar.name, kind) != null) return SongSidecars.Taken.HELD
        val data = sidecar.unpack()?.takeIf { it.size <= SheetMusicStore.MAX_ENTRY_BYTES } ?: return SongSidecars.Taken.STALE
        when (kind) {
            SheetMusicStore.Kind.SCORE -> when (SheetScoreParser.parse(String(data, Charsets.UTF_8))) {
                is SheetParse.Ok -> Unit
                // Same engraving, newer format: for a newer app
                SheetParse.NewerVersion -> return SongSidecars.Taken.FOREIGN
                is SheetParse.Invalid -> return SongSidecars.Taken.STALE
            }
            SheetMusicStore.Kind.MUSICXML -> if (!isWholeMusicXml(data)) return SongSidecars.Taken.STALE
            SheetMusicStore.Kind.CHART -> if (ChordChartParser.parse(String(data, Charsets.UTF_8)) == null) return SongSidecars.Taken.STALE
            // Never synced: whether this device's server made a chart, or has a newer one, is its own to ask again
            SheetMusicStore.Kind.NO_CHART, SheetMusicStore.Kind.SEEN -> return SongSidecars.Taken.FOREIGN
        }
        return try {
            store.write(sidecar.name, kind, data)
            SongSidecars.Taken.STORED
        } catch (e: Exception) {
            // A full disk: not here, but still good in Drive
            SongSidecars.Taken.FOREIGN
        }
    }

    /** The store keys of [song]'s levels (its one file for a plain song); a level too long for sheet music has none. */
    fun levelKeys(song: SongContent): List<String> {
        if (song.cacheKey.isNotEmpty()) synchronized(keyCache) { keyCache[song.cacheKey] }?.let { return it }
        val midi = song.midi
        val keys = MidiVariants.ordered(MidiVariants.read(midi).keys).ifEmpty { listOf(null) }
            .map { MidiVariants.extract(midi, it) }
            .filter { it.isNotEmpty() && it.size <= MAX_MIDI_BYTES }
            .map { SheetMusicStore.keyFor(it) }
            .distinct()
        if (song.cacheKey.isNotEmpty()) synchronized(keyCache) {
            if (keyCache.size > 4096) keyCache.clear()
            keyCache[song.cacheKey] = keys
        }
        return keys
    }

    companion object {
        /** The server takes one level's MIDI up to 384 KB (app/sheet_music.py MAX_MIDI_BYTES). */
        const val MAX_MIDI_BYTES = 384 * 1024

        private val VERSION = SheetMusicStore.ENGRAVING.toString()

        /** Hashing every level of a library is the slow part of a sync: kept per file for the app's run. */
        private val keyCache = HashMap<String, List<String>>()

        private fun kindName(kind: SheetMusicStore.Kind) = "sheet-${kind.extension}"

        private fun kindOf(name: String) = SYNCED.firstOrNull { kindName(it) == name }

        /** What goes to Drive: all but what this device remembers of its server. */
        private val SYNCED = SheetMusicStore.Kind.entries - SheetMusicStore.Kind.NO_CHART - SheetMusicStore.Kind.SEEN

        /** A MusicXML document from its declaration to its closing tag: never one cut off. */
        internal fun isWholeMusicXml(data: ByteArray): Boolean {
            val text = String(data, Charsets.UTF_8)
            return text.startsWith("<?xml") && text.contains("<score-partwise") && text.trimEnd().endsWith("</score-partwise>")
        }
    }
}
