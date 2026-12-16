package com.lumenchord.pianoweave.ui.screens.pianoroll.settings

import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.sheet.ChartLyrics

/** A choice of how a song's music is written: its title, and each option's word and what a screen reader says for it. */
internal class ChartChoice<T>(val title: Int, val label: (T) -> Int, val spoken: (T) -> Int)

/** The choices the settings and the export screen share, so both call everything the same. */
internal object ChartChoices {
    /** The chord chart's lyrics: the options are [ChartLyrics.choices]. */
    val LYRICS = ChartChoice<ChartLyrics>(
        R.string.lyrics_setting,
        { when (it) { ChartLyrics.OFF -> R.string.lyrics_off; ChartLyrics.BESIDE -> R.string.lyrics_beside; ChartLyrics.BELOW -> R.string.lyrics_below } },
        { when (it) { ChartLyrics.OFF -> R.string.lyrics_off_spoken; ChartLyrics.BESIDE -> R.string.lyrics_beside_spoken; ChartLyrics.BELOW -> R.string.lyrics_below_spoken } }
    )
    /** The sheet music's lyrics, under its notes or not. */
    val SHEET_LYRICS = ChartChoice<Boolean>(R.string.lyrics_setting, { if (it) R.string.lyrics_on else R.string.lyrics_off }, { if (it) R.string.lyrics_on_spoken else R.string.lyrics_off_spoken })
    /** The chords' names: true for simple ones. */
    val NAMES = ChartChoice<Boolean>(R.string.chords_names, { if (it) R.string.chords_names_simple else R.string.chords_names_full }, { if (it) R.string.chords_names_simple_spoken else R.string.chords_names_full_spoken })
    /** Sections that come back: true for their names only. */
    val REPEATS = ChartChoice<Boolean>(R.string.chords_repeats, { if (it) R.string.chords_repeats_short else R.string.chords_repeats_full }, { if (it) R.string.chords_repeats_short_spoken else R.string.chords_repeats_full_spoken })
}
