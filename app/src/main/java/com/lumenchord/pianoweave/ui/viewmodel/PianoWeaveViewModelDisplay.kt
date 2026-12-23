package com.lumenchord.pianoweave.ui.viewmodel

import androidx.annotation.StringRes
import com.lumenchord.pianoweave.str
import android.widget.Toast
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartLyrics
import com.lumenchord.pianoweave.midi.drumNotesEnabled
import com.lumenchord.pianoweave.util.isDebuggable
import android.content.Context
import com.lumenchord.pianoweave.util.AppPrefs

/**
 * Which keys the piano roll shows. [All] is the whole keyboard, as always (the default); [Song] the range the song
 * uses, in whole octaves; [Follow] a two-octave window that moves with the music; [Custom] a range of one's own.
 */
enum class KeyboardRange(@StringRes private val labelRes: Int) {
    All(R.string.keyboard_range_all), Song(R.string.keyboard_range_song), Follow(R.string.keyboard_range_follow), Custom(R.string.keyboard_range_custom);

    val label: String get() = str(labelRes)

    companion object {
        fun fromName(name: String?): KeyboardRange = entries.firstOrNull { it.name == name } ?: All
    }
}

/** Debug builds: the Learn header's pill as the server decides ([Auto]), or forced to credits or to support. */
enum class HeaderPillOverride(val label: String) {
    Auto("Automatic"), Credits("Credits"), Support("Support me");

    fun next(): HeaderPillOverride = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromName(name: String?): HeaderPillOverride = entries.firstOrNull { it.name == name } ?: Auto
    }
}

internal fun PianoWeaveViewModel.setIncludeDrumNotesImpl(context: Context, include: Boolean) {
    if (!context.isDebuggable) return
    includeDrumNotes = include
    AppPrefs.get(context).edit().putBoolean(AppPrefs.DEBUG_DRUM_NOTES, include).apply()
}

internal fun PianoWeaveViewModel.cycleHeaderPillImpl(context: Context) {
    headerPillOverride = headerPillOverride.next()
    AppPrefs.get(context).edit().putString(AppPrefs.DEBUG_HEADER_PILL, headerPillOverride.name).apply()
}

/** The lowest and highest keys of the piano (A0, C8). */
const val PIANO_LOWEST = 21
const val PIANO_HIGHEST = 108

internal fun PianoWeaveViewModel.loadDisplayPreferences(context: Context) {
    val prefs = AppPrefs.get(context)
    isNoteNamesEnabled = prefs.getBoolean(AppPrefs.IS_NOTE_NAMES_ENABLED, true)
    isSongMapEnabled = prefs.getBoolean(AppPrefs.IS_SONG_MAP_ENABLED, false)
    // Versions before the chord view kept only whether sheet music was shown
    rollView = RollView.fromName(prefs.getString(AppPrefs.ROLL_VIEW, null))
        ?: if (prefs.getBoolean(AppPrefs.IS_SHEET_MUSIC_VIEW, false)) RollView.SHEET_MUSIC else RollView.FALLING_NOTES
    isChordChartSimple = prefs.getBoolean(AppPrefs.IS_CHORD_CHART_SIMPLE, false)
    showLyricsInSheet = prefs.getBoolean(AppPrefs.SHOW_LYRICS_SHEET, false)
    showLyricsInChords = prefs.getBoolean(AppPrefs.SHOW_LYRICS_CHORDS, true)
    isChordChartFoldingRepeats = prefs.getBoolean(AppPrefs.CHORDS_FOLD_REPEATS, false)
    chordPosition = com.lumenchord.pianoweave.sheet.ChordPosition.fromName(prefs.getString(AppPrefs.CHORDS_POSITION, null))
    keyboardRange = KeyboardRange.fromName(prefs.getString(AppPrefs.KEYBOARD_RANGE, null))
    customRangeLow = prefs.getInt(AppPrefs.CUSTOM_RANGE_LOW, 33).coerceIn(PIANO_LOWEST, PIANO_HIGHEST - 12)
    customRangeHigh = prefs.getInt(AppPrefs.CUSTOM_RANGE_HIGH, 96).coerceIn(customRangeLow + 12, PIANO_HIGHEST)
    includeDrumNotes = drumNotesEnabled(context.isDebuggable, prefs.getBoolean(AppPrefs.DEBUG_DRUM_NOTES, false))
    headerPillOverride = if (context.isDebuggable) HeaderPillOverride.fromName(prefs.getString(AppPrefs.DEBUG_HEADER_PILL, null))
    else HeaderPillOverride.Auto
}

internal fun PianoWeaveViewModel.setNoteNamesEnabledImpl(context: Context, enabled: Boolean) {
    isNoteNamesEnabled = enabled
    AppPrefs.get(context).edit().putBoolean(AppPrefs.IS_NOTE_NAMES_ENABLED, enabled).apply()
}

internal fun PianoWeaveViewModel.setSongMapEnabledImpl(context: Context, enabled: Boolean) {
    isSongMapEnabled = enabled
    AppPrefs.get(context).edit().putBoolean(AppPrefs.IS_SONG_MAP_ENABLED, enabled).apply()
}

/** What the piano roll shows, in the order a leftward swipe goes through them (a rightward one goes back). */
enum class RollView {
    FALLING_NOTES, SHEET_MUSIC, CHORDS;

    val next: RollView get() = entries[(ordinal + 1) % entries.size]
    val previous: RollView get() = entries[(ordinal + entries.size - 1) % entries.size]

    companion object {
        fun fromName(name: String?): RollView? = entries.firstOrNull { it.name == name }
    }
}

internal fun PianoWeaveViewModel.setRollViewImpl(context: Context, view: RollView) {
    rollView = view
    AppPrefs.get(context).edit()
        .putString(AppPrefs.ROLL_VIEW, view.name)
        // What an older version reads, if the app is ever put back
        .putBoolean(AppPrefs.IS_SHEET_MUSIC_VIEW, view == RollView.SHEET_MUSIC)
        .apply()
    // Found: no tip for the swipe now
    markPianoRollHintDone(context, AppPrefs.HINT_SHEET_SWIPE)
}

/** Lyrics shown or not in [view] (sheet music or chords). */
internal fun PianoWeaveViewModel.setShowLyricsImpl(context: Context, view: RollView, show: Boolean) {
    when (view) {
        RollView.SHEET_MUSIC -> {
            showLyricsInSheet = show
            if (show && isSheetLyricsApproximate) Toast.makeText(context, R.string.lyrics_approximate, Toast.LENGTH_LONG).show()
        }
        RollView.CHORDS -> showLyricsInChords = show
        RollView.FALLING_NOTES -> return
    }
    AppPrefs.get(context).edit().putBoolean(if (view == RollView.SHEET_MUSIC) AppPrefs.SHOW_LYRICS_SHEET else AppPrefs.SHOW_LYRICS_CHORDS, show).apply()
}

/** What a song has that the settings of its sheet music and chords depend on. */
data class OpenSongMusic(
    val hasLyrics: Boolean, val isMetered: Boolean, val hasRepeats: Boolean,
    /** Newer versions of its music, and what can be gone back from; [answer] does either. */
    val updates: com.lumenchord.pianoweave.sheet.MusicUpdates = com.lumenchord.pianoweave.sheet.MusicUpdates.NONE,
    val answer: (MusicAnswer, Set<com.lumenchord.pianoweave.sheet.MusicPart>) -> Unit = { _, _ -> }
)

/** The chord chart's lyrics as chosen for a song [isMetered] or not; the place beside or below is kept through *off*. */
internal fun PianoWeaveViewModel.setChartLyricsImpl(context: Context, lyrics: ChartLyrics, isMetered: Boolean) {
    lyrics.position(chordPosition, isMetered).let { if (it != chordPosition) setChordPositionImpl(context, it) }
    setShowLyricsImpl(context, RollView.CHORDS, lyrics != ChartLyrics.OFF)
}

internal fun PianoWeaveViewModel.setChordChartSimpleImpl(context: Context, simple: Boolean) {
    isChordChartSimple = simple
    AppPrefs.get(context).edit().putBoolean(AppPrefs.IS_CHORD_CHART_SIMPLE, simple).apply()
}

internal fun PianoWeaveViewModel.setChordPositionImpl(context: Context, position: com.lumenchord.pianoweave.sheet.ChordPosition) {
    chordPosition = position
    AppPrefs.get(context).edit().putString(AppPrefs.CHORDS_POSITION, position.name).apply()
}

internal fun PianoWeaveViewModel.setKeyboardRangeImpl(context: Context, range: KeyboardRange) {
    keyboardRange = range
    AppPrefs.get(context).edit().putString(AppPrefs.KEYBOARD_RANGE, range.name).apply()
}

/** A custom range of at least an octave, within the piano. */
internal fun PianoWeaveViewModel.setCustomRangeImpl(context: Context, low: Int, high: Int) {
    val lo = low.coerceIn(PIANO_LOWEST, PIANO_HIGHEST - 12)
    val hi = high.coerceIn(lo + 12, PIANO_HIGHEST)
    customRangeLow = lo
    customRangeHigh = hi
    AppPrefs.get(context).edit().putInt(AppPrefs.CUSTOM_RANGE_LOW, lo).putInt(AppPrefs.CUSTOM_RANGE_HIGH, hi).apply()
}
