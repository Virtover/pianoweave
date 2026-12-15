package com.lumenchord.pianoweave.ui.viewmodel

import android.content.Context
import android.util.Log
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecarSync
import com.lumenchord.pianoweave.cloud.sectionNameStore
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.SectionNameStore
import com.lumenchord.pianoweave.sheet.SectionNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Section names the user gave a song's chord chart (SectionNames): kept per song on the device, apart from the chart,
// and synced through Drive with the song (a sidecar of their own, SectionNameSidecars).

private const val TAG = "SectionNames"

/** The key [song]'s names are kept by: its MIDI file's hash (as stored, without sidecars), or null if it can't be read. */
private fun songKeyOf(song: StoredMidi): String? =
    runCatching { SectionNameStore.songKey(SongContent(song.file).midi) }.getOrNull()

/** [song]'s section names; none when it has none or can't be read. Blocking: call off the main thread. */
internal fun sectionNamesOf(context: Context, song: StoredMidi): SectionNames =
    songKeyOf(song)?.let { sectionNameStore(context).read(it) } ?: SectionNames.EMPTY

internal suspend fun loadSectionNamesImpl(context: Context, song: StoredMidi): SectionNames =
    withContext(Dispatchers.IO) { sectionNamesOf(context, song) }

/**
 * Names section [index] of [chart] [name] (blank: back to the guess), for [song]; with [wholeGroup], every section
 * with the same chords. Kept at once, then synced: Drive gets it at the next return to the app, as sheet music made.
 * Returns the names as they are now.
 */
internal suspend fun PianoWeaveViewModel.renameSectionImpl(
    context: Context,
    song: StoredMidi,
    chart: ChordChart,
    index: Int,
    name: String,
    wholeGroup: Boolean
): SectionNames {
    val names = withContext(Dispatchers.IO) {
        val key = songKeyOf(song) ?: return@withContext null
        val store = sectionNameStore(context)
        // Read again here: a sync may have brought names since the chart was opened
        val renamed = (store.read(key) ?: SectionNames.EMPTY).renamed(chart, index, name, wholeGroup, System.currentTimeMillis())
        try {
            store.write(key, renamed)
            renamed
        } catch (e: Exception) {
            Log.w(TAG, "Keeping a section name failed", e)
            null
        }
    } ?: return loadSectionNamesImpl(context, song)
    Log.i(TAG, "Renamed a section of '${song.metadata.title}'")
    SongSidecarSync.markChanged(context)
    catchUpCloudBackupImpl(context)
    return names
}

/** [song] is deleted: its section names go with it (its Drive file, which carried them, goes too). */
internal fun forgetSectionNames(context: Context, song: StoredMidi) {
    songKeyOf(song)?.let { sectionNameStore(context).delete(it) }
}
