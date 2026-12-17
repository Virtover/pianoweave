package com.lumenchord.pianoweave.sheet

import android.content.Context
import com.lumenchord.pianoweave.R
import com.lumenchord.pianoweave.billing.APP_LOCALE
import java.text.DateFormat
import java.util.Date

/** Words of the chord chart and the PDF headers, from string resources, so each language words them its own way. */
object ChartText {

    /** A section's guessed name in this language (`chorus` → "Chorus"). */
    fun guessedName(context: Context, code: String): String = context.getString(
        when (code) {
            "intro" -> R.string.section_intro
            "verse" -> R.string.section_verse
            "pre_chorus" -> R.string.section_pre_chorus
            "chorus" -> R.string.section_chorus
            "bridge" -> R.string.section_bridge
            "interlude" -> R.string.section_interlude
            "outro" -> R.string.section_outro
            else -> R.string.section_section
        }
    )

    /** [section] as headed: the user's label for it, else the guess with its number ("Verse 2"). */
    fun sectionName(context: Context, section: ChartSection): String = section.label ?: suggestedName(context, section)

    /** [section] with how often it is played in a row, for a line of text: "Bridge ×2". */
    fun sectionTitle(context: Context, section: ChartSection): String =
        if (section.times > 1) context.getString(R.string.section_times, sectionName(context, section), section.times)
        else sectionName(context, section)

    /** The server's guess for [section], numbered among the sections it guessed the same. */
    fun suggestedName(context: Context, section: ChartSection): String {
        val name = guessedName(context, section.name)
        return if (section.number > 0) context.getString(R.string.section_numbered, name, section.number) else name
    }

    /** The names offered while renaming, in this language: the server's guesses, in the order a song goes. */
    fun suggestions(context: Context): List<String> =
        listOf("intro", "verse", "pre_chorus", "chorus", "bridge", "interlude", "outro").map { guessedName(context, it) }

    /** "F major". */
    fun keyName(context: Context, key: ChartKey): String =
        context.getString(if (key.isMinor) R.string.key_minor else R.string.key_major, key.tonic)

    /** The song's key moved [semitones], with its relative when the chart names both: "F major / D minor". */
    fun songKey(context: Context, chart: ChordChart, semitones: Int): String {
        val key = keyName(context, ChordSymbols.key(chart.key, semitones))
        val relative = chart.relative ?: return key
        return context.getString(R.string.key_with_relative, key, keyName(context, ChordSymbols.key(relative, semitones)))
    }

    /** The score's own key (its signature and mode) when there is no chart, moved [semitones]. */
    fun scoreKey(context: Context, score: SheetScore, semitones: Int): String = keyName(context, scoreKey(score, semitones))

    fun scoreKey(score: SheetScore, semitones: Int): ChartKey {
        val fifths = SheetTranspose.fifths(score.fifths, semitones)
        val major = Math.floorMod(fifths * 7, 12)
        val pc = if (score.isMinor) (major + 9) % 12 else major
        return ChartKey(ChordSymbols.pitchName(pc, fifths), pc, score.isMinor, fifths)
    }

    /** "72 BPM", or "≈ 72 BPM (64–80)" for a tempo that moves; null when the chart has none (not metered). */
    fun tempo(context: Context, tempo: ChartTempo?): String? = when {
        tempo == null -> null
        tempo.steady || tempo.min == tempo.max -> context.getString(R.string.header_bpm, tempo.bpm)
        else -> context.getString(R.string.header_bpm_range, tempo.bpm, tempo.min, tempo.max)
    }

    /**
     * A chord as a screen reader should say it: "F sharp minor seven", "D over F sharp", not the letters of `F#m7`.
     */
    fun spoken(context: Context, parts: ChordSymbols.Parts): String {
        val root = note(context, parts.root)
        val quality = when (parts.quality) {
            "m" -> R.string.chord_spoken_m
            "7" -> R.string.chord_spoken_7
            "maj7" -> R.string.chord_spoken_maj7
            "m7" -> R.string.chord_spoken_m7
            "sus4" -> R.string.chord_spoken_sus4
            "sus2" -> R.string.chord_spoken_sus2
            "dim" -> R.string.chord_spoken_dim
            "add9" -> R.string.chord_spoken_add9
            "madd9" -> R.string.chord_spoken_madd9
            else -> null
        }
        val chord = quality?.let { context.getString(R.string.chord_spoken_quality, root, context.getString(it)) } ?: root
        return parts.bass?.let { context.getString(R.string.chord_spoken_over, chord, note(context, it)) } ?: chord
    }

    private fun note(context: Context, name: String): String = when {
        name.endsWith("#") -> context.getString(R.string.chord_spoken_sharp, name.dropLast(1))
        name.length == 2 && name.endsWith("b") -> context.getString(R.string.chord_spoken_flat, name.dropLast(1))
        else -> name
    }

    /** "+2" or "−3" (a real minus), for "Transposed +2". */
    fun signed(semitones: Int): String = if (semitones > 0) "+$semitones" else "−${-semitones}"

    /**
     * The facts line under a PDF's title: key, tempo and meter (when metered), level, length and transposition, each
     * a whole phrase of its own, joined by a separator.
     */
    fun facts(
        context: Context,
        score: SheetScore,
        chart: ChordChart?,
        semitones: Int,
        level: String?
    ): String {
        val parts = ArrayList<String>()
        val key = if (chart != null) songKey(context, chart, semitones) else scoreKey(context, score, semitones)
        parts += context.getString(R.string.header_key, key)
        if (chart != null && chart.metered) {
            tempo(context, chart.tempo)?.let { parts += it }
            meters(score, chart)?.let { parts += context.getString(R.string.header_meter, it) }
        }
        level?.let { parts += context.getString(R.string.header_level, it) }
        parts += context.getString(R.string.header_length, ChordChartLayout.clock(score.endMs))
        if (semitones != 0) parts += context.getString(R.string.header_transposed, signed(semitones))
        return parts.joinToString(context.getString(R.string.header_separator))
    }

    /** The line under a chord chart's title, as the chart's own first line: "D major · 70 BPM · 4/4", and a transposition. */
    fun chartFacts(context: Context, score: SheetScore, chart: ChordChart, semitones: Int): String {
        val parts = ArrayList<String>()
        parts += songKey(context, chart, semitones)
        if (!chart.metered) parts += context.getString(R.string.header_no_bars)
        else {
            tempo(context, chart.tempo)?.let { parts += it }
            meters(score, chart)?.let { parts += it }
        }
        if (semitones != 0) parts += context.getString(R.string.header_transposed, signed(semitones))
        return parts.joinToString(context.getString(R.string.header_separator))
    }

    /** "4/4", or, in a song that changes metre, each, the one it is mostly in first ("4/4, 3/4"); an ellipsis after three. */
    fun meters(score: SheetScore, chart: ChordChart): String? {
        val all = Meters.of(score, chart.meter ?: return null)
        return all.take(3).joinToString(", ") { (beats, type) -> "$beats/$type" } + if (all.size > 3) "…" else ""
    }

    /** "Piano Weave · 15 Dec 2026", for a PDF's top right. */
    fun madeBy(context: Context, now: Date = Date()): String =
        context.getString(R.string.header_made_by, context.getString(R.string.app_name), DateFormat.getDateInstance(DateFormat.MEDIUM, APP_LOCALE).format(now))

    /** The song's link, shown on its PDFs, when it came from one (not an upload): the link alone, no app key. */
    fun sourceLink(videoUrl: String): String? =
        videoUrl.substringBefore('#').trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }
}
