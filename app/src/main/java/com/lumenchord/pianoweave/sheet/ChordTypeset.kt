package com.lumenchord.pianoweave.sheet

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit

/**
 * A chord symbol set as printed chord sheets set it: the root full size, the quality (`m7`, `sus4`, `add9`) smaller
 * and raised, a slash bass a little smaller on the line. For the chord view and the chord chart PDF alike.
 */
object ChordTypeset {
    fun annotated(parts: ChordSymbols.Parts, size: TextUnit): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(fontSize = size)) { append(parts.root) }
        if (parts.quality.isNotEmpty()) {
            // A minor's "m" stays on the line, as it is read with the root; the rest is raised
            val lowered = if (parts.quality.startsWith("m") && !parts.quality.startsWith("maj")) "m" else ""
            if (lowered.isNotEmpty()) withStyle(SpanStyle(fontSize = size * 0.82f)) { append(lowered) }
            val raised = parts.quality.removePrefix(lowered)
            if (raised.isNotEmpty()) withStyle(SpanStyle(fontSize = size * 0.62f, baselineShift = BaselineShift(0.55f))) { append(raised) }
        }
        parts.bass?.let { withStyle(SpanStyle(fontSize = size * 0.8f)) { append("/$it") } }
    }
}
