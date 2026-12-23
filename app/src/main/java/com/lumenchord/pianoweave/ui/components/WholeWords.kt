package com.lumenchord.pianoweave.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * For the `autoSize` of a label in a narrow place: its usual size, [fontSize], and smaller only where a word would
 * otherwise be broken in the middle ("Abbreche|n") or cut, as longer words of some languages are on small phones or in
 * large type. Not for what users write, which may end in "…".
 */
@Composable
fun wholeWords(fontSize: TextUnit = LocalTextStyle.current.fontSize): TextAutoSize {
    // In large type the smallest is still as large as it is in normal type
    val smallest = SMALLEST / LocalDensity.current.fontScale.coerceIn(1f, 1.2f)
    return WholeWords(fontSize, (fontSize.value * smallest).sp)
}

/** A title on one line, smaller down to [minFontSize] where it must be; only where even that is too wide does it wrap, at its usual size. */
@Composable
fun OneLineTitle(text: String, style: TextStyle, minFontSize: TextUnit, modifier: Modifier = Modifier, stepSize: TextUnit = 0.25.sp) {
    // Asked again when the room changes
    var wraps by remember(text, LocalDensity.current, LocalConfiguration.current) { mutableStateOf(false) }
    Text(
        text = text,
        style = style,
        maxLines = if (wraps) 4 else 1,
        softWrap = wraps,
        autoSize = if (wraps) wholeWords(style.fontSize) else TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = style.fontSize, stepSize = stepSize),
        onTextLayout = { if (!wraps && it.hasVisualOverflow) wraps = true },
        modifier = modifier
    )
}

/**
 * Side by side, or one under another where that leaves too little room for words: on the smallest phones and in large type.
 * [content] gives its parts the modifier it is called with, by their weight in the row (0: as wide as it needs, at most 150 dp).
 */
@Composable
fun RowOrColumn(spacing: Dp, modifier: Modifier = Modifier, least: Dp = 240.dp, content: @Composable (part: (Float) -> Modifier) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    if (maxWidth < least * LocalDensity.current.fontScale) Column(verticalArrangement = Arrangement.spacedBy(spacing)) { content { Modifier.fillMaxWidth() } }
    else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(spacing), Alignment.CenterVertically) { content { if (it > 0f) Modifier.weight(it) else Modifier.widthIn(max = 150.dp) } }
}

private const val SMALLEST = 0.6f

/** The spaces French sets before "?" and "!", which must not be left alone on a line. */
private const val NO_BREAK = "\u00A0\u202F"

private data class WholeWords(val maxFontSize: TextUnit, val minFontSize: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        var size = maxFontSize.value
        while (size > minFontSize.value) {
            if (performLayout(constraints, text, size.sp).isWhole()) return size.sp
            size -= 0.5f
        }
        return minFontSize
    }
}

private fun TextLayoutResult.isWhole(): Boolean {
    // hasVisualOverflow alone is also true for a fraction of a pixel
    if (multiParagraph.didExceedMaxLines || hasVisualOverflow && (multiParagraph.height > size.height + 1 || (0 until lineCount).any { getLineRight(it) - getLineLeft(it) > size.width + 1 })) return false
    val text = layoutInput.text
    return (1 until lineCount).none { line ->
        val at = getLineStart(line)
        at in 1 until text.length && (text[at - 1].isLetterOrDigit() && text[at].isLetterOrDigit() || text[at - 1] in NO_BREAK || text[at] in NO_BREAK)
    }
}
