package com.lumenchord.pianoweave.ui.viewmodel

import android.content.Context
import android.util.Log
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.cloud.SongContent
import com.lumenchord.pianoweave.cloud.SongSidecarSync
import com.lumenchord.pianoweave.cloud.chordEdits
import com.lumenchord.pianoweave.cloud.lyricEdits
import com.lumenchord.pianoweave.cloud.songLyrics
import com.lumenchord.pianoweave.sheet.LyricEdits
import com.lumenchord.pianoweave.sheet.SongLyrics
import com.lumenchord.pianoweave.cloud.sectionLayouts
import com.lumenchord.pianoweave.midi.StoredMidi
import com.lumenchord.pianoweave.sheet.ChartSection
import com.lumenchord.pianoweave.sheet.ChordChart
import com.lumenchord.pianoweave.sheet.ChordEdits
import com.lumenchord.pianoweave.sheet.EditHistory
import com.lumenchord.pianoweave.sheet.SectionLayout
import com.lumenchord.pianoweave.sheet.SongFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

// What the user made of a song's chord chart: its sections (SectionLayout) and its chord edits (ChordEdits), each kept
// per song on the device, apart from the chart, and synced through Drive with the song as a sidecar kind of its own.
// Every change goes through keep(): written (each file atomically), recorded for undo, then synced.

private const val TAG = "ChordChartEdits"

/** The user's sections, chord edits and lyrics of one song; nulls where they made none. */
data class SongChartEdits(val layout: SectionLayout?, val chords: ChordEdits?, val lyrics: LyricEdits? = null) {
    companion object {
        val NONE = SongChartEdits(null, null)
    }
}

/**
 * A song's edits as the chord view shows them, and whether there is anything to undo or redo; with the lyrics its
 * video's captions gave ([captions]), which the user's own replace.
 */
data class ChartEditState(
    val edits: SongChartEdits,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val captions: SongLyrics? = null,
    /** The edit an undo would take back ([EditHistory.last]), and the one just kept (0: nothing changed or kept). */
    val last: Long = 0,
    val kept: Long = 0
) {
    companion object {
        val NONE = ChartEditState(SongChartEdits.NONE)
    }
}

/** The key [song]'s edits are kept by: its MIDI file's hash (as stored, without sidecars), or null if it can't be read. */
internal fun songKeyOf(song: StoredMidi): String? =
    runCatching { SongFileStore.songKey(SongContent(song.file).midi) }.getOrNull()

private fun read(context: Context, key: String) =
    SongChartEdits(sectionLayouts(context).read(key), chordEdits(context).read(key), lyricEdits(context).read(key))

/** [song]'s lyrics as shown: the user's own, else its captions'; none where it has neither. Blocking. */
internal fun songLyricsOf(context: Context, song: StoredMidi): List<com.lumenchord.pianoweave.sheet.LyricLine> {
    val key = songKeyOf(song) ?: return emptyList()
    return com.lumenchord.pianoweave.sheet.Lyrics.shown(songLyrics(context).read(key), lyricEdits(context).read(key))
}

/** [song]'s edits. Blocking: call off the main thread. */
internal fun chartEditsOf(context: Context, song: StoredMidi): SongChartEdits =
    songKeyOf(song)?.let { read(context, it) } ?: SongChartEdits.NONE

private fun PianoWeaveViewModel.stateOf(context: Context, key: String) = chartHistories[key].let {
    ChartEditState(read(context, key), it?.canUndo == true, it?.canRedo == true, songLyrics(context).read(key), it?.last ?: 0)
}

internal suspend fun PianoWeaveViewModel.loadChartEditsImpl(context: Context, song: StoredMidi): ChartEditState =
    withContext(Dispatchers.IO) { songKeyOf(song)?.let { stateOf(context, it) } ?: ChartEditState.NONE }

/**
 * Keeps what [change] makes of [song]'s edits (it gets the edits as they are and the time). With [record], it is a step
 * to undo. Kept at once, then synced: Drive gets it at the next return to the app.
 */
private suspend fun PianoWeaveViewModel.keep(
    context: Context,
    song: StoredMidi,
    record: Boolean = true,
    change: (SongChartEdits, Long) -> SongChartEdits
): ChartEditState {
    val key = withContext(Dispatchers.IO) { songKeyOf(song) } ?: return ChartEditState.NONE
    val history = chartHistories.getOrPut(key) { EditHistory() }
    var step = 0L
    val kept = chartEditLock.withLock { withContext(Dispatchers.IO) {
        // Read again here: a sync may have brought another device's since the chart was opened
        val before = read(context, key)
        val after = change(before, System.currentTimeMillis())
        try {
            // Each file whole or not at all; the two are independent edits, either may stand alone
            if (after.layout != before.layout) after.layout?.let { sectionLayouts(context).write(key, it) }
            if (after.chords != before.chords) after.chords?.let { chordEdits(context).write(key, it) }
            if (after.lyrics != before.lyrics) after.lyrics?.let { lyricEdits(context).write(key, it) }
            if (record) step = history.record(before, after)
            after != before
        } catch (e: Exception) {
            Log.w(TAG, "Keeping a chart edit failed", e)
            false
        }
    } }
    if (kept) {
        SongSidecarSync.markChanged(context)
        catchUpCloudBackupImpl(context)
    }
    return withContext(Dispatchers.IO) { stateOf(context, key).copy(kept = step) }
}

/**
 * Labels [section] of [chart] (found by its start) [label] (blank: back to the guess); with [wholeGroup], every section
 * with the same chords. The first edit makes the user's layout from the chart's sections ([unitTotal] its units).
 */
internal suspend fun PianoWeaveViewModel.renameSectionImpl(
    context: Context,
    song: StoredMidi,
    chart: ChordChart,
    unitTotal: Int,
    section: ChartSection,
    label: String,
    wholeGroup: Boolean
): ChartEditState {
    val numbered = { name: String, n: Int -> context.getString(R.string.section_numbered, name, n) }
    Log.i(TAG, "Renaming a section of '${song.metadata.title}'")
    return keep(context, song) { edits, now ->
        val base = SectionLayout.editable(chart, unitTotal, edits.layout, now)
        val index = base.indexAt(section.start)
        if (index < 0) edits else edits.copy(layout = base.renamed(index, label, wholeGroup, now, numbered))
    }
}

/**
 * Any edit of [song]'s chart from the editor ([what] names it in the log): [change] gets the edits as they are now
 * (read again, after any sync) and the time, and gives the edits to keep; one step to undo.
 */
internal suspend fun PianoWeaveViewModel.editChartImpl(
    context: Context,
    song: StoredMidi,
    what: String,
    change: (SongChartEdits, Long) -> SongChartEdits
): ChartEditState {
    Log.i(TAG, "Chart edit ($what) of '${song.metadata.title}'")
    return keep(context, song, change = change)
}

/** Back to the generated chart: its sections, its chords, its lyrics (the captions'), or any of them. A reset syncs as an edit, and can be undone. */
internal suspend fun PianoWeaveViewModel.resetChartImpl(
    context: Context,
    song: StoredMidi,
    sections: Boolean,
    chords: Boolean,
    lyrics: Boolean = false
): ChartEditState {
    Log.i(TAG, "Resetting the chart of '${song.metadata.title}' (sections $sections, chords $chords, lyrics $lyrics)")
    return keep(context, song) { edits, now ->
        SongChartEdits(
            layout = if (sections) edits.layout?.reset(now) else edits.layout,
            chords = if (chords) edits.chords?.reset(now) else edits.chords,
            lyrics = if (lyrics) edits.lyrics?.let { LyricEdits(now, emptyList(), isReset = true) } else edits.lyrics
        )
    }
}

/**
 * Undoes ([redo] false) or redoes the last edit of [song]: the state it gives back is kept as a new edit. With [only],
 * undone only if the last edit is still that one ([ChartEditState.last]).
 */
internal suspend fun PianoWeaveViewModel.undoChartEditImpl(context: Context, song: StoredMidi, redo: Boolean, only: Long? = null): ChartEditState {
    Log.i(TAG, "${if (redo) "Redo" else "Undo"} of a chart edit of '${song.metadata.title}'")
    // The step is taken under the edit lock, so an edit still being kept is undone, not the one before it
    val key = withContext(Dispatchers.IO) { songKeyOf(song) } ?: return ChartEditState.NONE
    val history = chartHistories[key] ?: return loadChartEditsImpl(context, song)
    return keep(context, song, record = false) { edits, now ->
        val target = if (redo) history.redo() else history.undo(only)
        if (target == null) edits else restore(edits, target, now)
    }
}

/** [current] made into [target] again, made now: what was there and isn't in [target] is reset, so it stays gone. */
internal fun restore(current: SongChartEdits, target: SongChartEdits, now: Long) = SongChartEdits(
    // The lyrics as they were, made now (or given back to the captions, made now)
    lyrics = when {
        target.lyrics == null || target.lyrics.isReset -> current.lyrics?.let { LyricEdits(now, emptyList(), isReset = true) }
        else -> LyricEdits(now, target.lyrics.lines)
    },
    layout = when {
        target.layout == null -> current.layout?.reset(now)
        current.layout == null -> target.layout.restored(target.layout, now)
        else -> current.layout.restored(target.layout, now)
    },
    chords = when {
        target.chords == null -> current.chords?.reset(now)
        else -> (current.chords ?: ChordEdits(target.chords.unitIsBars, emptyList())).restored(target.chords, now)
    }
)

/** [song] is deleted: what the user made of its chart goes with it (its Drive file, which carried it, goes too). */
internal fun forgetChartEdits(context: Context, song: StoredMidi) {
    val key = songKeyOf(song) ?: return
    runCatching { SongFileStore(File(context.filesDir, "section_layouts")).delete(key) }
    runCatching { SongFileStore(File(context.filesDir, "chord_edits")).delete(key) }
    runCatching { SongFileStore(File(context.filesDir, "lyric_edits")).delete(key) }
    runCatching { SongFileStore(File(context.filesDir, "song_lyrics")).delete(key) }
    runCatching { SongFileStore(File(context.filesDir, "music_choices")).delete(key) }
    runCatching { SongFileStore(File(context.filesDir, "song_jobs")).delete(key) }
}
