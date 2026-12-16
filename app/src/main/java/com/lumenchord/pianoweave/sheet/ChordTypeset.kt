package com.lumenchord.pianoweave.sheet

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit

/**
 * A chord symbol set as printed chord sheets set it: the root full size, the quality (`m7`, `sus4`, `add9`) smaller
 * and raised, a slash bass a little smaller on the line. For the chord view and the chord chart PDF alike.
 */
object ChordTypeset {
    /** The raised part of a quality, beside the root. */
    private const val RAISED = 2f / 3f

    fun annotated(parts: ChordSymbols.Parts, size: TextUnit): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(fontSize = size)) { append(parts.root) }
        if (parts.quality.isNotEmpty()) {
            // A minor's "m" stays on the line, as it is read with the root; the rest is raised
            val lowered = if (parts.quality.startsWith("m") && !parts.quality.startsWith("maj")) "m" else ""
            if (lowered.isNotEmpty()) withStyle(SpanStyle(fontSize = size)) { append(lowered) }
            val raised = parts.quality.removePrefix(lowered)
            if (raised.isNotEmpty()) withStyle(SpanStyle(fontSize = size * RAISED, fontWeight = FontWeight.SemiBold, baselineShift = BaselineShift(0.5f))) { append(raised) }
        }
        parts.bass?.let { withStyle(SpanStyle(fontSize = size * 0.8f)) { append("/$it") } }
    }

    private val TYPED = Regex("^([A-Ga-g][#♯b♭]?)([^/]*)(/.*)?$")

    /**
     * A chord as it is being typed, set as [annotated] sets one, character for character (so the cursor stays where it
     * is): the root, then the quality smaller and raised (a minor's "m" on the line), a slash bass a little smaller.
     * Text that doesn't start like a chord is left plain.
     */
    fun typed(text: String, size: TextUnit): AnnotatedString {
        val m = TYPED.find(text) ?: return AnnotatedString(text)
        val (root, quality, bass) = m.destructured
        return buildAnnotatedString {
            withStyle(SpanStyle(fontSize = size)) { append(root) }
            val lowered = if (quality.startsWith("m") && !quality.startsWith("maj")) "m" else ""
            if (lowered.isNotEmpty()) withStyle(SpanStyle(fontSize = size)) { append(lowered) }
            val raised = quality.removePrefix(lowered)
            if (raised.isNotEmpty()) withStyle(SpanStyle(fontSize = size * RAISED, fontWeight = FontWeight.SemiBold, baselineShift = BaselineShift(0.5f))) { append(raised) }
            if (bass.isNotEmpty()) withStyle(SpanStyle(fontSize = size * 0.8f)) { append(bass) }
        }
    }
}
