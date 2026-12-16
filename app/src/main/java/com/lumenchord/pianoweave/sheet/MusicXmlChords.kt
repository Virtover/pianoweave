package com.lumenchord.pianoweave.sheet

/**
 * A MusicXML file from the server with the chord symbols of the chart that is shown: the server writes those of its
 * newest chart, which the user may have chosen not to show. Only its `harmony` elements are exchanged, as the server
 * writes them (app/sheet_music.py `_write_harmony`); the notes are the sheet music's own.
 */
object MusicXmlChords {
    private val HARMONY = Regex("<harmony[ >].*?</harmony>", RegexOption.DOT_MATCHES_ALL)
    private val MEASURE = Regex("<measure [^>]*>")
    private val KINDS = mapOf(
        "" to "major", "m" to "minor", "7" to "dominant", "maj7" to "major-seventh", "m7" to "minor-seventh", "sus4" to "suspended-fourth",
        "sus2" to "suspended-second", "dim" to "diminished", "add9" to "major", "madd9" to "minor"
    )

    /** [xml] with [chart]'s chords (of [score], moved [semitones]); null when it isn't the same bars. */
    fun with(xml: String, score: SheetScore, chart: ChordChart, semitones: Int): String? {
        val plain = HARMONY.replace(xml, "")
        val starts = MEASURE.findAll(plain).toList()
        if (starts.size != score.measures.size) return null
        val changes = chart.changes.filter { it.chord != null }.groupBy { it.measure }
        val out = StringBuilder(plain.length + changes.size * 200).append(plain, 0, starts.first().range.first)
        for ((i, start) in starts.withIndex()) {
            val end = starts.getOrNull(i + 1)?.range?.first ?: plain.length
            // After the bar's attributes, where it has any: what the server does too
            val open = start.range.last + 1
            val at = if (plain.startsWith("<attributes>", open)) plain.indexOf("</attributes>", open).takeIf { it in 0 until end }?.plus("</attributes>".length) ?: open else open
            out.append(plain, start.range.first, at)
            for (c in changes[i].orEmpty()) harmony(out, ChordSymbols.parts(chart.chords[c.chord!!], false, semitones, chart.key.fifths), c.start - score.measures[i].start)
            out.append(plain, at, end)
        }
        return out.toString()
    }

    private fun harmony(out: StringBuilder, chord: ChordSymbols.Parts, offset: Int) {
        val kind = KINDS[chord.quality] ?: return
        fun note(name: String, tag: String) {
            out.append("<$tag><$tag-step>${name[0]}</$tag-step>")
            if (name.length > 1) out.append("<$tag-alter>${if (name[1] == '#') 1 else -1}</$tag-alter>")
            out.append("</$tag>")
        }
        out.append("<harmony print-frame=\"no\">")
        note(chord.root, "root")
        out.append("<kind text=\"${chord.quality}\">$kind</kind>")
        chord.bass?.let { note(it, "bass") }
        if (chord.quality.endsWith("add9")) out.append("<degree><degree-value>9</degree-value><degree-alter>0</degree-alter><degree-type>add</degree-type></degree>")
        if (offset > 0) out.append("<offset>$offset</offset>")
        out.append("<staff>1</staff></harmony>")
    }
}
