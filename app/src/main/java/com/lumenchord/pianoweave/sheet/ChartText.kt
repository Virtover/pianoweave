package com.lumenchord.pianoweave.sheet

import android.content.Context
import com.lumenchord.pianoweave.R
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

    /** Section [index] as headed: the user's name for it, else the guess with its number ("Verse 2"). */
    fun sectionName(context: Context, chart: ChordChart, index: Int, names: SectionNames): String {
        names.nameOf(chart, index)?.let { user ->
            return if (user.ordinal > 0) context.getString(R.string.section_numbered, user.name, user.ordinal) else user.name
        }
        return suggestedName(context, chart.sections[index])
    }

    /** The server's guess for [section], numbered among the sections it guessed the same. */
    fun suggestedName(context: Context, section: ChartSection): String {
        val name = guessedName(context, section.name)
        return if (section.number > 0) context.getString(R.string.section_numbered, name, section.number) else name
    }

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
    fun scoreKey(context: Context, score: SheetScore, semitones: Int): String {
        val fifths = SheetTranspose.fifths(score.fifths, semitones)
        val major = Math.floorMod(fifths * 7, 12)
        val pc = if (score.isMinor) (major + 9) % 12 else major
        return keyName(context, ChartKey(ChordSymbols.pitchName(pc, fifths), pc, score.isMinor, fifths))
    }

    /** "72 BPM", or "≈ 72 BPM (64–80)" for a tempo that moves; null when the chart has none (not metered). */
    fun tempo(context: Context, tempo: ChartTempo?): String? = when {
        tempo == null -> null
        tempo.steady || tempo.min == tempo.max -> context.getString(R.string.header_bpm, tempo.bpm)
        else -> context.getString(R.string.header_bpm_range, tempo.bpm, tempo.min, tempo.max)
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
            chart.meter?.let { (beats, type) -> parts += context.getString(R.string.header_meter, beats, type) }
        }
        level?.let { parts += context.getString(R.string.header_level, it) }
        parts += context.getString(R.string.header_length, ChordChartLayout.clock(score.endMs))
        if (semitones != 0) parts += context.getString(R.string.header_transposed, signed(semitones))
        return parts.joinToString(context.getString(R.string.header_separator))
    }

    /** "Piano Weave · 15 Dec 2026", for a PDF's top right. */
    fun madeBy(context: Context, now: Date = Date()): String =
        context.getString(R.string.header_made_by, context.getString(R.string.app_name), DateFormat.getDateInstance(DateFormat.MEDIUM).format(now))

    /** The song's link, shown on its PDFs, when it came from one (not an upload): the link alone, no app key. */
    fun sourceLink(videoUrl: String): String? =
        videoUrl.substringBefore('#').trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }
}
